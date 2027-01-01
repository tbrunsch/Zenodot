package dd.kms.zenodot.v2.java.impl.interpreter;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodot.v2.core.access.Access;
import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.access.AccessListener;
import dd.kms.zenodot.v2.core.access.AccessTargets;
import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.core.access.Tags;
import dd.kms.zenodot.v2.core.access.UnknownTarget;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.eval.RunGuard;
import dd.kms.zenodot.v2.core.eval.Scope;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.java.api.completion.CompletionProvider;
import dd.kms.zenodot.v2.java.api.completion.CompletionRequest;
import dd.kms.zenodot.v2.java.api.eval.*;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.syntax.nodes.InstanceOfNode;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;
import dd.kms.zenodot.v2.java.types.TypeInference;

import java.lang.reflect.Member;
import java.util.*;
import java.util.function.Supplier;

/**
 * The implementation of {@link EvaluationContext}. A context is immutable; derived contexts share the
 * {@link RunState} and the {@link RunGuard}.
 */
final class Context implements EvaluationContext
{
	final RunState						run;
	final RunGuard						guard;
	final Policy						policy;
	final Scope<LocalVariable>			scope;
	private final Value					thisValue;
	private final Expectation			expectation;

	private final JumpTargets			jumpTargets;
	private final PatternVariables		patternVariables;

	/**
	 * See {@link #evaluateAssignmentTarget}
	 */
	private final boolean				assignmentTarget;

	Context(RunState run, RunGuard guard, Policy policy, Scope<LocalVariable> scope, Value thisValue, Expectation expectation, JumpTargets jumpTargets, PatternVariables patternVariables) {
		this(run, guard, policy, scope, thisValue, expectation, jumpTargets, patternVariables, false);
	}

	private Context(RunState run, RunGuard guard, Policy policy, Scope<LocalVariable> scope, Value thisValue, Expectation expectation, JumpTargets jumpTargets, PatternVariables patternVariables, boolean assignmentTarget) {
		this.run = run;
		this.guard = guard;
		this.policy = policy;
		this.scope = scope;
		this.thisValue = thisValue;
		this.expectation = expectation;
		this.jumpTargets = jumpTargets;
		this.patternVariables = patternVariables;
		this.assignmentTarget = assignmentTarget;
	}

	Context withPolicy(Policy policy) {
		return policy == this.policy ? this : new Context(run, guard, policy, scope, thisValue, expectation, jumpTargets, patternVariables);
	}

	Context withExpectation(Expectation expectation) {
		return expectation == this.expectation && !assignmentTarget ? this : new Context(run, guard, policy, scope, thisValue, expectation, jumpTargets, patternVariables);
	}

	Context withScope(Scope<LocalVariable> scope) {
		return new Context(run, guard, policy, scope, thisValue, expectation, jumpTargets, patternVariables);
	}

	Context withGuard(RunGuard guard) {
		return new Context(run, guard, policy, scope, thisValue, expectation, jumpTargets, patternVariables);
	}

	Context withJumpTargets(JumpTargets jumpTargets) {
		return new Context(run, guard, policy, scope, thisValue, expectation, jumpTargets, patternVariables);
	}

	/**
	 * Returns a context for one execution of the body of a lambda or method
	 */
	Context forBody(Scope<LocalVariable> scope) {
		return new Context(run, guard, policy, scope, thisValue, expectation, jumpTargets, new PatternVariables());
	}

	JumpTargets getJumpTargets() {
		return jumpTargets;
	}

	/*
	 * Evaluation
	 */
	@Override
	public Value evaluate(Node node) {
		return evaluate(node, Expectation.NONE);
	}

	@Override
	public Value evaluate(Node node, Expectation expectation) {
		return evaluateWith(node, withExpectation(expectation));
	}

	/**
	 * Evaluates the left side of an assignment with {@code =}. An execution does not read the field or array element,
	 * because it is only written: Java neither reports an invalid index nor a target of {@code null} before the right side
	 * has been evaluated (JLS 15.26.1).
	 */
	Value evaluateAssignmentTarget(Node node) {
		Value value = evaluateWith(node, new Context(run, guard, policy, scope, thisValue, Expectation.NONE, jumpTargets, patternVariables, true));
		return checkIsObject(node, value);
	}

	/**
	 * Whether the current node is the target of an assignment with {@code =}, which does not read it
	 */
	boolean isAssignmentTarget() {
		return assignmentTarget;
	}

	/**
	 * Whether the current node is an assignment target whose value must not be read
	 */
	boolean isWriteOnly() {
		return assignmentTarget && policy.execution;
	}

	private Value evaluateWith(Node node, Context nodeCtx) {
		guard.step(run.text, node);
		Class<? extends Node> nodeClass = node.getClass();
		NodeHandler<Node> handler = run.config.findHandler(nodeClass);
		if (handler == null) {
			// a bug of the extension that creates the node, not an error in the text
			throw new IllegalStateException("No handler is registered for " + nodeClass.getName() + ". The extension that adds this node must call ResolverBuilder.handler() for it.");
		}
		if (run.config.isExtensionNodeClass(nodeClass)) {
			// the handler of an extension need not report its node kind itself
			recordConstruct(node, nodeClass, AccessKind.CALL);
			beforeAccess(node, nodeClass, AccessKind.CALL, null, new Object[0]);
			Value value = evaluateExtensionNode(handler, node, nodeCtx);
			if (policy.execution && value.isIndeterminate()) {
				// a bug of the extension that would only show up later, e.g. as a wrong result of the script
				throw new IllegalStateException("The handler of " + nodeClass.getSimpleName() + " returned an unknown value in an execution");
			}
			return value;
		}
		return handler.evaluate(node, nodeCtx);
	}

	/**
	 * An exception in the handler of an extension is an exception of the script, which can catch it, e.g. the
	 * {@link ClassCastException} of {@code (Channel) value.getObject()} for a wrong element of a {@code List<Channel>}.
	 * If the handler fails for the known values of an analysis, then only the types count, because it is up to the execution
	 * whether the node is evaluated at all. A handler that fails without values has a bug, so its exception reaches the host.
	 */
	private static Value evaluateExtensionNode(NodeHandler<Node> handler, Node node, Context ctx) {
		try {
			return handler.evaluate(node, ctx);
		} catch (NodeException | Signals.ControlFlowSignal | Signals.ScriptException | Signals.CompletionFound | Signals.CompletionFailed e) {
			throw e;
		} catch (RuntimeException e) {
			if (ctx.isExecution()) {
				throw new Signals.ScriptException(node, e);
			}
			if (ctx.isEvaluateValues()) {
				return handler.evaluate(node, ctx.typesOnly());
			}
			throw e;
		}
	}

	@Override
	public Value evaluateObject(Node node) {
		return evaluateObject(node, Expectation.NONE);
	}

	@Override
	public Value evaluateObject(Node node, Expectation expectation) {
		return checkIsObject(node, evaluate(node, expectation));
	}

	Value checkIsObject(Node node, Value value) {
		switch (value.getKind()) {
			case OBJECT:	return value;
			case TYPE:		throw error(node, "Expected an expression, but found type '" + value.getDeclaredType() + "'");
			case PACKAGE:	throw error(node, "Expected an expression, but found package '" + value.getPackageName() + "'");
			default:		throw error(node, "Expected an expression, but found an expression of type void");
		}
	}

	@Override
	public Expectation getExpectation() {
		return expectation;
	}

	/*
	 * Policy
	 */
	@Override
	public boolean isEvaluateValues() {
		return policy.evaluateValues;
	}

	@Override
	public boolean isExecuteSideEffects() {
		return policy.executeSideEffects;
	}

	@Override
	public boolean isUseRuntimeTypes() {
		return policy.useRuntimeTypes;
	}

	@Override
	public boolean isExecution() {
		return policy.execution;
	}

	boolean isLenient() {
		return policy.lenient;
	}

	@Override
	public Value createValue(@Nullable Object object, JavaType declaredType) {
		return policy.evaluateValues ? Value.of(object, declaredType) : Value.indeterminate(declaredType);
	}

	@Override
	public JavaType getEffectiveType(Value value) {
		JavaType declaredType = value.getDeclaredType();
		if (!policy.useRuntimeTypes) {
			return declaredType;
		}
		Object object = value.getObjectOrIndeterminate();
		if (object == null || object == Value.INDETERMINATE || declaredType.isPrimitive()) {
			return declaredType;
		}
		return run.cache.getRuntimeType(TypeInference.getType(declaredType), object.getClass());
	}

	/**
	 * Checks that a value whose members or elements are about to be used is an instance of its declared type. It may be
	 * none if the declared type results from a type argument: a {@code List<Channel>} can contain a {@code String},
	 * because type arguments are not checked. Java throws the {@link ClassCastException} at the same places, not when
	 * the element is read as an {@code Object}.<br>
	 * If runtime types are used, the declared type does not matter.
	 */
	void checkIsInstanceOfDeclaredType(Node node, Value value) {
		Object object = value.getObjectOrIndeterminate();
		Class<?> declaredClass = value.getDeclaredClass();
		if (!policy.execution || policy.useRuntimeTypes || value.getKind() != Value.Kind.OBJECT || object == null || object == Value.INDETERMINATE
			|| declaredClass == null || declaredClass.isPrimitive() || declaredClass.isInstance(object)) {
			return;
		}
		JavaHandlers.failedCast(this, node, JavaTypes.of(object.getClass()), value.getDeclaredType());
	}

	@Override
	public Value getThis() {
		return policy.evaluateValues ? thisValue : Value.indeterminate(thisValue.getDeclaredType());
	}

	Value getThisUnchecked() {
		return thisValue;
	}

	@Override
	public ParserSettings getSettings() {
		return run.settings;
	}

	@Override
	public String getText() {
		return run.text;
	}

	/*
	 * Variables
	 */
	@Override
	@Nullable
	public Value lookupVariable(String name) {
		LocalVariable variable = scope.lookup(name);
		if (variable == null || variable.calledMethod != null) {
			return null;
		}
		if (policy == Policy.CONSTANTS) {
			return variable.constant == null ? Value.indeterminate(variable.declaredType) : Value.of(variable.constant, variable.declaredType);
		}
		Object object = policy.evaluateValues ? variable.getValue() : Value.INDETERMINATE;
		Value.Setter setter = !variable.isAssignable() ? null : policy.setVariables ? variable::setValue : value -> {};
		return Value.of(object, variable.declaredType, setter);
	}

	@Override
	public void declareVariable(Node node, String name, Value value, boolean isFinal) {
		declareVariable(node, name, value, isFinal, null);
	}

	/**
	 * @param constant	the value if it is a constant variable (see {@link Constants}), otherwise {@code null}
	 */
	void declareVariable(Node node, String name, Value value, boolean isFinal, @Nullable Object constant) {
		Object object = policy.evaluateValues ? value.getObjectOrIndeterminate() : Value.INDETERMINATE;
		declareVariable(node, LocalVariable.local(name, value.getDeclaredType(), object, isFinal, node.getStart(), constant));
	}

	/**
	 * Declares a variable without an initializer. If it is final, it can be assigned once.
	 */
	void declareUnassignedVariable(Node node, String name, Value defaultValue, boolean isFinal) {
		Object object = policy.evaluateValues ? defaultValue.getObjectOrIndeterminate() : Value.INDETERMINATE;
		declareVariable(node, isFinal
			? LocalVariable.blankFinal(name, defaultValue.getDeclaredType(), object, node.getStart(), policy.execution)
			: LocalVariable.local(name, defaultValue.getDeclaredType(), object, false, node.getStart(), null));
	}

	/**
	 * Returns the value of a constant variable, or {@code null} if there is none with that name
	 */
	@Nullable
	Object getConstant(String name) {
		LocalVariable variable = scope.lookup(name);
		return variable == null ? null : variable.constant;
	}

	private void declareVariable(Node node, LocalVariable variable) {
		checkIsNotDeclared(node, variable.name);
		scope.declare(variable.name, variable);
	}

	private void checkIsNotDeclared(Node node, String name) {
		if (scope.lookup(name) != null && isLocalVariableName(name)) {
			throw error(node, "Variable '" + name + "' is already defined");
		}
	}

	/**
	 * Creates the variable of a pattern. It gets visible where the condition is known to be true, see {@link PatternVariables}.
	 */
	void createPatternVariable(InstanceOfNode node, JavaType type, @Nullable Object value) {
		NameNode variable = Objects.requireNonNull(node.getVariable());
		checkIsNotDeclared(variable, variable.getName());
		Object object = policy.evaluateValues ? value : Value.INDETERMINATE;
		patternVariables.put(node, LocalVariable.local(variable.getName(), type, object, node.isVariableFinal(), variable.getStart(), null));
	}

	/**
	 * Returns a context for a part of the text that is only executed if {@code condition} has the given value
	 */
	Context withPatternVariables(Node condition, boolean value) {
		if (PatternVariables.getMatchingPatterns(condition, value).isEmpty()) {
			return this;
		}
		Context ctx = withNewScope();
		ctx.declarePatternVariables(condition, value);
		return ctx;
	}

	/**
	 * Declares the variables of the patterns that match if {@code condition} has the given value
	 */
	void declarePatternVariables(Node condition, boolean value) {
		for (InstanceOfNode node : PatternVariables.getMatchingPatterns(condition, value)) {
			if (patternVariables.get(node) == null) {
				// only possible for a part of the text that is analysed, but not executed
				createPatternVariable(node, Types.resolve(typesOnly(), node.getType()), Value.INDETERMINATE);
			}
			declareVariable(node.getVariable(), patternVariables.get(node));
		}
	}

	private boolean isLocalVariableName(String name) {
		// user variables (in the root scope) may be shadowed by local variables
		for (Scope<LocalVariable> s = scope; s != null; s = s.getParent()) {
			if (s.isDeclaredLocally(name)) {
				return s.getParent() != null;
			}
		}
		return false;
	}

	@Override
	public Context withNewScope() {
		return withScope(scope.createChild());
	}

	@Override
	public Context typesOnly() {
		return withPolicy(policy.typesOnly());
	}

	/**
	 * Returns a context for a part of the text that is known not to be executed
	 */
	Context skipped() {
		return withPolicy(policy.skipped());
	}

	/*
	 * Errors
	 */
	@Override
	public NodeException error(Node node, String message) {
		return new NodeException(node, message, null);
	}

	@Override
	public NodeException error(Node node, String message, Throwable cause) {
		return new NodeException(node, message, cause);
	}

	/**
	 * Creates the error for a type mismatch. In a lenient analysis (dynamic typing), the mismatch may be
	 * caused by a value whose runtime type is not known yet. Then the check is left to the execution.
	 */
	RuntimeException typeError(Node node, String message, Value... involvedValues) {
		if (policy.lenient) {
			for (Value value : involvedValues) {
				if (value != null && value.isIndeterminate()) {
					return unresolvableUntilRuntime();
				}
			}
		}
		return error(node, message);
	}

	/**
	 * Ends the lenient analysis of a statement at a member that can only be resolved at runtime
	 */
	Signals.UnresolvableUntilRuntime unresolvableUntilRuntime() {
		run.unresolvedUntilRuntime = true;
		return new Signals.UnresolvableUntilRuntime();
	}

	/*
	 * Code completion
	 */
	@Override
	public boolean isCompletionTarget(Node node) {
		return run.isCompletionTarget(node);
	}

	@Override
	public boolean containsCompletionTarget(Node node) {
		return run.containsCompletionTarget(node);
	}

	@Override
	public Value accessMember(Node node, Value target, NameNode name, @Nullable List<Node> arguments) {
		return JavaHandlers.accessMember(this, node, target, name, Collections.emptyList(), arguments);
	}

	@Override
	@SuppressWarnings("unchecked")
	public void completeIfTarget(Node node, @Nullable Value qualifier, Expectation expectation) {
		completeIfTarget(node, qualifier, expectation, CompletionRequest.NameContext.EXPRESSION);
	}

	@Override
	public void completeTypeIfTarget(Node node, @Nullable Value qualifier) {
		completeIfTarget(node, qualifier, Expectation.NONE, CompletionRequest.NameContext.TYPE);
	}

	@Override
	@SuppressWarnings("unchecked")
	public void completeIfTarget(Node node, @Nullable Value qualifier, Expectation expectation, CompletionRequest.NameContext nameContext) {
		if (!run.isCompletionTarget(node)) {
			return;
		}
		CompletionRequest request = new CompletionRequest(node, this, run.caretPosition, qualifier, expectation, nameContext);
		Set<CodeCompletion> completions = new LinkedHashSet<>();
		try {
			for (CompletionProvider<?> provider : run.config.findCompletionProviders(node.getClass())) {
				completions.addAll(((CompletionProvider<Node>) provider).getCompletions(node, request));
			}
		} catch (NodeException e) {
			// e.g. members of null: an error at the caret that must not be ignored like errors in incomplete text
			throw new Signals.CompletionFailed(e);
		}
		throw new Signals.CompletionFound(ImmutableList.copyOf(completions));
	}

	/*
	 * Constructs and tags
	 */
	@Override
	public void recordConstruct(Node node, Object construct, AccessKind kind) {
		recordConstruct(node, node, construct, kind, null);
	}

	void recordConstruct(Node node, Node expression, Object construct, AccessKind kind, @Nullable Class<?> targetClass) {
		recordConstruct(node, expression, construct, kind, targetClass, () -> KnownValues.ofUnknownCall(construct));
	}

	/**
	 * @param node			the part of the text that names the construct
	 * @param expression	the whole expression
	 * @param targetClass	the class whose field or method is accessed, see {@link #getTags(Object, Class)}
	 * @param knownValues	returns what the analysis knows about the object and the arguments. Only called if it is needed.
	 */
	void recordConstruct(Node node, Node expression, Object construct, AccessKind kind, @Nullable Class<?> targetClass, Supplier<KnownValues> knownValues) {
		if (!run.collectConstructUses || isPrimitiveType(construct) || run.constructUses.containsKey(getKey(node, construct, kind))) {
			return;
		}
		ConstructUse constructUse = new ConstructUse(run.text, node, expression, construct, kind, run.config.getTags(), targetClass, getTags(construct, targetClass));
		if (kind == AccessKind.REFERENCE) {
			run.constructUses.put(getKey(node, construct, kind), constructUse);
			return;
		}
		AccessTargets accessTargets = run.config.getAccessTargets();
		KnownValues values = accessTargets.hasProviders(construct, targetClass) ? knownValues.get() : KnownValues.ofUnknownCall(construct);
		accessTargets.visit(new Access(constructUse, values.getInstance(), values.getArguments()), access -> {
			run.constructUses.putIfAbsent(getKey(node, access.getConstruct(), access.getKind()), access.getUse());
			if (access.getConstruct() instanceof UnknownTarget) {
				run.unresolvedUntilRuntime = true;
			}
		});
	}

	private static String getKey(Node node, Object construct, AccessKind kind) {
		return node.getStart() + ":" + node.getEnd() + ":" + kind + ":" + construct;
	}

	@Override
	public void beforeAccess(Node node, Object construct, AccessKind kind, @Nullable Object instance, Object[] arguments) {
		beforeAccess(node, node, construct, kind, instance, arguments);
	}

	void beforeAccess(Node node, Node expression, Object construct, AccessKind kind, @Nullable Object instance, Object[] arguments) {
		List<AccessListener> listeners = run.config.getAccessListeners();
		if (!policy.executeSideEffects || listeners.isEmpty()) {
			return;
		}
		Class<?> targetClass = instance == null ? null : instance.getClass();
		ConstructUse use = new ConstructUse(run.text, node, expression, construct, kind, run.config.getTags(), targetClass, getTags(construct, targetClass));
		Access access = new Access(use, instance, Collections.unmodifiableList(Arrays.asList(arguments)));
		run.config.getAccessTargets().visit(access, a -> informListeners(listeners, node, a));
	}

	private void informListeners(List<AccessListener> listeners, Node node, Access access) {
		guard.pauseTimeout(run.text, node, g -> {
			for (AccessListener listener : listeners) {
				try {
					listener.beforeAccess(access);
				} catch (Throwable t) {
					// the guard remembers it, so neither a finally block nor the called code can swallow it
					throw guard.stop(new Signals.AccessDenied(node, "Access to " + access.getConstruct() + " has been denied: " + t.getMessage(), t));
				}
			}
			return null;
		});
	}

	/**
	 * Primitive types such as {@code int} are no constructs a script accesses. They would only be noise in the report.
	 */
	private static boolean isPrimitiveType(Object construct) {
		return construct instanceof Class && ((Class<?>) construct).isPrimitive();
	}

	/**
	 * Which tags a member inherits depends on the class of the object: in {@code class Both extends Impl implements Deletable}, the
	 * method {@code Impl.delete()} implements {@code Deletable.delete()}, although {@code Impl} does not know that interface.
	 */
	private Set<String> getTags(Object construct, @Nullable Class<?> targetClass) {
		Tags tags = run.config.getTags();
		if (tags.isEmpty()) {
			return Collections.emptySet();
		}
		if (!(construct instanceof Member) || targetClass == null || targetClass == ((Member) construct).getDeclaringClass()) {
			return run.tagsByConstruct.computeIfAbsent(construct, c -> tags.getTags(c, false));
		}
		return run.tagsByConstruct.computeIfAbsent(Arrays.asList(construct, targetClass), key -> tags.getTags(construct, targetClass, false));
	}
}
