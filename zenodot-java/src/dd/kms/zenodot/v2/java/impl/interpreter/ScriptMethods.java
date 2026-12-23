package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.eval.Scope;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.java.api.eval.Expectation;
import dd.kms.zenodot.v2.java.api.eval.JavaTypes;
import dd.kms.zenodot.v2.java.api.eval.NodeException;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.syntax.nodes.*;

import java.util.*;
import java.util.stream.Collectors;

/**
 * The methods declared in a script. They belong to the run. See the concept, section "Methods".
 */
final class ScriptMethods
{
	private static final String	MAIN	= "main";

	private final Map<String, List<ScriptMethod>>	methodsByName	= new LinkedHashMap<>();
	private final Map<Node, ScriptMethod>			methodsByNode	= new IdentityHashMap<>();

	/**
	 * Names of methods whose signature has an error. Their calls cause no further errors.
	 */
	private final Set<String>						failedNames		= new HashSet<>();

	/**
	 * The scope of the top-level variables of the script. Its parent contains the user variables.
	 */
	private Scope<LocalVariable>					scriptScope		= new Scope<>();

	/**
	 * Returns the methods with the name {@code name}; the list is empty if there are none
	 */
	List<ScriptMethod> getMethods(String name) {
		return methodsByName.getOrDefault(name, Collections.emptyList());
	}

	List<ScriptMethod> getMethods() {
		return methodsByName.values().stream().flatMap(List::stream).collect(Collectors.toList());
	}

	boolean isDeclared(String name) {
		return methodsByName.containsKey(name) || failedNames.contains(name);
	}

	/*
	 * Declaration
	 */

	/**
	 * Evaluates the statements of a script. The methods are declared after the imports, which their signatures may
	 * use, and before the other statements, because a method can be called before its declaration.
	 */
	static Value evaluateScript(Context ctx, List<Node> statements) {
		int headerSize = 0;
		while (headerSize < statements.size() && isHeader(statements.get(headerSize))) {
			headerSize++;
		}
		JavaHandlers.evaluateStatements(ctx, statements.subList(0, headerSize));
		ctx.run.scriptMethods.declareAll(ctx, statements);
		return JavaHandlers.evaluateStatements(ctx, statements.subList(headerSize, statements.size()));
	}

	private static boolean isHeader(Node statement) {
		return statement instanceof ImportNode || statement instanceof UnsupportedDeclarationNode;
	}

	private void declareAll(Context ctx, List<Node> statements) {
		scriptScope = ctx.scope;
		Set<String> precedingVariables = new HashSet<>();
		for (Node statement : statements) {
			if (statement instanceof LocalVariableDeclarationNode) {
				for (VariableDeclaratorNode declarator : ((LocalVariableDeclarationNode) statement).getDeclarators()) {
					precedingVariables.add(declarator.getName().getName());
				}
			} else if (statement instanceof MethodDeclarationNode) {
				MethodDeclarationNode declaration = (MethodDeclarationNode) statement;
				Set<String> visibleVariables = new HashSet<>(precedingVariables);
				tolerateErrors(ctx, () -> declare(ctx, declaration, visibleVariables));
				for (TypeNode exceptionType : declaration.getExceptionTypes()) {
					tolerateErrors(ctx, () -> checkExceptionType(ctx, exceptionType));
				}
			}
		}
		tolerateErrors(ctx, () -> checkMain(ctx, statements));
	}

	private static void tolerateErrors(Context ctx, Runnable runnable) {
		try {
			runnable.run();
		} catch (NodeException e) {
			if (!ctx.run.tolerant) {
				throw e;
			}
			Interpreter.record(ctx.run, e);
		}
	}

	private void declare(Context ctx, MethodDeclarationNode declaration, Set<String> precedingVariables) {
		String name = declaration.getName().getName();
		ScriptMethod method;
		try {
			Class<?> returnType = resolveType(ctx, declaration.getReturnType());
			List<MethodParameterNode> parameters = declaration.getParameters();
			Class<?>[] parameterTypes = new Class<?>[parameters.size()];
			for (int i = 0; i < parameterTypes.length; i++) {
				parameterTypes[i] = resolveParameterType(ctx, parameters.get(i));
			}
			method = new ScriptMethod(declaration, returnType, parameterTypes, precedingVariables);
		} catch (NodeException e) {
			failedNames.add(name);
			throw e;
		}
		List<ScriptMethod> overloads = methodsByName.computeIfAbsent(name, n -> new ArrayList<>());
		for (ScriptMethod overload : overloads) {
			if (Arrays.equals(overload.getParameterTypes(), method.getParameterTypes())) {
				throw ctx.error(declaration.getName(), "Method '" + Executables.format(method) + "' is already defined");
			}
		}
		overloads.add(method);
		methodsByNode.put(declaration, method);
	}

	private static Class<?> resolveType(Context ctx, TypeNode type) {
		if (Types.isVar(ctx, type)) {
			throw ctx.error(type, "'var' is not allowed in the signature of a method");
		}
		return Types.resolve(ctx, type);
	}

	private static Class<?> resolveParameterType(Context ctx, MethodParameterNode parameter) {
		Class<?> type = resolveType(ctx, parameter.getType());
		if (type == void.class) {
			throw ctx.error(parameter.getType(), "Parameters cannot be of type void");
		}
		return Types.getArrayClass(type, parameter.isVarArgs() ? 1 : 0);
	}

	/**
	 * {@code throws} has no effect, because scripts need not handle checked exceptions. Only its types are checked.
	 */
	private static void checkExceptionType(Context ctx, TypeNode exceptionType) {
		Class<?> type = Types.resolve(ctx, exceptionType);
		if (!Throwable.class.isAssignableFrom(type)) {
			throw ctx.error(exceptionType, "Expected a Throwable, but found '" + JavaTypes.of(type).getName() + "'");
		}
	}

	/**
	 * A script that consists of declarations and a method {@code main} would do nothing. This is what remains if one
	 * removes the class around a Java program.
	 */
	private void checkMain(Context ctx, List<Node> statements) {
		if (getMethods(MAIN).isEmpty() || ctx.run.caretPosition >= 0) {
			return;
		}
		for (Node statement : statements) {
			boolean isDeclaration = isHeader(statement)
				|| statement instanceof MethodDeclarationNode
				|| statement instanceof EmptyStatementNode
				|| statement instanceof LocalVariableDeclarationNode && !callsMain(statement);
			if (!isDeclaration) {
				return;
			}
		}
		throw ctx.error(getMethods(MAIN).get(0).declaration.getName(), "Method 'main' is not called automatically. Write its statements directly.");
	}

	private static boolean callsMain(Node node) {
		return node instanceof MethodCallNode && ((MethodCallNode) node).getName().getName().equals(MAIN)
			|| node.getChildren().stream().anyMatch(ScriptMethods::callsMain);
	}

	/*
	 * Analysis
	 */

	/**
	 * Analyses the body once types-only, like the body of a lambda. An execution run does nothing here, except for the
	 * body that contains the caret (code completion under dynamic typing).
	 */
	static Value evaluateDeclaration(MethodDeclarationNode node, Context ctx) {
		ScriptMethod method = ctx.run.scriptMethods.methodsByNode.get(node);
		if (isCaretInBody(ctx, node) || !ctx.isExecution() && method != null) {
			analyseBody(ctx.typesOnly(), node, method);
		}
		return Value.VOID;
	}

	private static boolean isCaretInBody(Context ctx, MethodDeclarationNode node) {
		int caretPosition = ctx.run.caretPosition;
		BlockNode body = node.getBody();
		boolean isAfterBody = caretPosition == body.getEnd() && ctx.getText().startsWith("}", body.getEnd() - 1);
		return caretPosition > body.getStart() && caretPosition <= body.getEnd() && !isAfterBody;
	}

	/**
	 * @param method	{@code null} if the signature has an error
	 */
	private static void analyseBody(Context ctx, MethodDeclarationNode node, @Nullable ScriptMethod method) {
		JumpTargets jumpTargets = method == null ? JumpTargets.lambdaBody(Expectation.NONE) : JumpTargets.methodBody(method);
		Context bodyCtx = ctx.run.scriptMethods.createBodyContext(ctx, node, Collections.emptySet()).withJumpTargets(jumpTargets);
		List<MethodParameterNode> parameters = node.getParameters();
		for (int i = 0; i < parameters.size(); i++) {
			Class<?> parameterType = method == null ? getTypeForCompletion(ctx, parameters.get(i)) : method.getParameterTypes()[i];
			declareParameter(bodyCtx, parameters.get(i), Value.indeterminate(JavaTypes.of(parameterType)));
		}
		bodyCtx.evaluate(node.getBody());
	}

	private static Class<?> getTypeForCompletion(Context ctx, MethodParameterNode parameter) {
		try {
			return resolveParameterType(ctx, parameter);
		} catch (NodeException e) {
			return Object.class;
		}
	}

	/*
	 * Call
	 */
	static Value call(Context ctx, Node callNode, ScriptMethod method, Object[] arguments) {
		MethodDeclarationNode declaration = method.declaration;
		Class<?> returnType = method.getReturnType();
		try {
			Context bodyCtx = ctx.run.scriptMethods.createBodyContext(ctx, declaration, method.precedingVariables)
				.withJumpTargets(JumpTargets.methodBody(method));
			for (int i = 0; i < arguments.length; i++) {
				declareParameter(bodyCtx, declaration.getParameters().get(i), Value.of(arguments[i], JavaTypes.of(method.getParameterTypes()[i])));
			}
			bodyCtx.evaluate(declaration.getBody());
		} catch (Signals.ReturnSignal returnSignal) {
			// the return statement has converted the value; a new value has no setter
			return returnType == void.class ? Value.VOID : Value.of(returnSignal.value.getObject(), JavaTypes.of(returnType));
		} catch (StackOverflowError e) {
			// endless recursion: scripts can catch it, like in Java
			throw new Signals.ScriptException(callNode, e);
		}
		if (returnType != void.class) {
			throw ctx.error(declaration.getName(), "Method '" + method.getName() + "' ended without returning a value");
		}
		return Value.VOID;
	}

	private static void declareParameter(Context bodyCtx, MethodParameterNode parameter, Value value) {
		bodyCtx.declareVariable(parameter.getName(), parameter.getName().getName(), value, parameter.isFinal());
	}

	/**
	 * Creates the context for the parameters and the body. The body sees the user variables and the script variables
	 * declared before the method in the text, but no variables of the caller. All of them are in the root scope, so
	 * parameters and local variables may shadow them.
	 *
	 * @param requiredVariables	names of script variables the body may use. Those that are not declared yet, because
	 *							the call precedes the declaration, are reported when they are used.
	 */
	private Context createBodyContext(Context ctx, MethodDeclarationNode declaration, Set<String> requiredVariables) {
		Scope<LocalVariable> visibleVariables = new Scope<>();
		for (String name : requiredVariables) {
			if (!scriptScope.isDeclaredLocally(name)) {
				visibleVariables.declare(name, LocalVariable.undeclared(name, declaration.getName().getName()));
			}
		}
		Scope<LocalVariable> userScope = scriptScope.getParent();
		for (String name : scriptScope.getNames()) {
			LocalVariable variable = scriptScope.lookup(name);
			if (variable.declarationStart >= declaration.getStart()) {
				variable = userScope == null ? null : userScope.lookup(name);
			}
			if (variable != null && !visibleVariables.isDeclaredLocally(name)) {
				visibleVariables.declare(name, variable);
			}
		}
		return ctx.withScope(visibleVariables.createChild());
	}

	/*
	 * Errors
	 */

	/**
	 * Reports a script variable that is used by a method called before the variable is declared
	 */
	static void checkVariableIsDeclared(Context ctx, NameNode node) {
		LocalVariable variable = ctx.scope.lookup(node.getName());
		if (variable != null && variable.calledMethod != null) {
			throw ctx.error(node, "Variable '" + node.getName() + "' has not been declared yet when '" + variable.calledMethod + "' is called");
		}
	}
}
