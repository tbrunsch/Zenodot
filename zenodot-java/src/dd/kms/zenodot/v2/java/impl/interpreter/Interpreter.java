package dd.kms.zenodot.v2.java.impl.interpreter;

import com.google.common.collect.ImmutableList;
import com.google.common.primitives.Primitives;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.eval.ExecutionAbortedError;
import dd.kms.zenodot.v2.core.eval.RunGuard;
import dd.kms.zenodot.v2.core.eval.Scope;
import dd.kms.zenodot.v2.core.nodes.ErrorNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.nodes.Nodes;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.core.parser.Diagnostic;
import dd.kms.zenodot.v2.core.parser.Diagnostics;
import dd.kms.zenodot.v2.core.parser.ParseResult;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExecutionAbortedException;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.SyntaxException;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.completion.CompletionRequest;
import dd.kms.zenodot.v2.java.api.eval.Expectation;
import dd.kms.zenodot.v2.java.api.eval.NodeException;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.result.ConstructReport;
import dd.kms.zenodot.v2.java.api.result.ExecutableArgumentInfo;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.impl.classes.ClassDataProvider;
import dd.kms.zenodot.v2.java.syntax.JavaGrammar;
import dd.kms.zenodot.v2.java.syntax.nodes.MethodCallNode;
import dd.kms.zenodot.v2.java.syntax.nodes.NewObjectNode;
import dd.kms.zenodot.v2.java.syntax.nodes.TypeNode;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;

import java.util.*;

/**
 * Runs the interpreter over a text: parsing, analysis, execution and code completion. See the concept,
 * section "Runs".
 */
public final class Interpreter
{
	private final ParserSettings			settings;
	private final ResolverConfiguration		config;
	private final Variables					variables;

	/**
	 * @param code	whether the texts are code (see {@link Source}). Code always has static typing (see
	 *				{@link dd.kms.zenodot.v2.java.api.CodeParser}), so its runs get settings with that mode.
	 */
	public Interpreter(ParserSettings settings, Variables variables, boolean code) {
		this.settings = code ? withStaticTyping(settings) : settings;
		// the original settings: the configuration does not depend on the mode, and the copy would create its own
		this.config = settings.getConfiguration();
		this.variables = variables;
	}

	private static ParserSettings withStaticTyping(ParserSettings settings) {
		return settings.getEvaluationMode() == EvaluationMode.STATIC_TYPING
			? settings
			: ParserSettingsBuilder.create(settings).evaluationMode(EvaluationMode.STATIC_TYPING).build();
	}

	/**
	 * The text to process: an expression or a sequence of statements ("code")
	 */
	public static final class Source
	{
		final String	text;
		final boolean	code;

		public Source(String text, boolean code) {
			this.text = text;
			this.code = code;
		}
	}

	/**
	 * {@code this} as object or, for compilation, only as type. The type arguments of an object are unknown.
	 */
	public static Value thisValue(@Nullable Object thisObject) {
		return Value.of(thisObject, JavaTypes.withUnknownArguments(thisObject == null ? Object.class : thisObject.getClass()));
	}

	public static Value thisType(JavaType thisType) {
		return Value.indeterminate(thisType);
	}

	private ParseResult parse(Source source) {
		return parse(source, -1);
	}

	/**
	 * @param caretPosition	the position at which the text is to be completed, otherwise -1
	 */
	private ParseResult parse(Source source, int caretPosition) {
		return source.code
			? Parser.parseStatements(config.getGrammar(), source.text, caretPosition)
			: Parser.parseExpression(config.getGrammar(), source.text, caretPosition);
	}

	/**
	 * The policy of an analysis whose text is executed later or not at all
	 */
	private static Policy getAnalysisPolicy(EvaluationMode mode) {
		return mode == EvaluationMode.DYNAMIC_TYPING ? Policy.lenientAnalysis() : Policy.analysis(mode);
	}

	/*
	 * Evaluation
	 */
	@Nullable
	public Object evaluate(Source source, Value thisValue, Expectation expectation) throws ParseException {
		ParseResult parseResult = parse(source);
		EvaluationMode mode = settings.getEvaluationMode();
		// the execution uses what the analysis has resolved, like the executions of a compiled text
		ResolutionCache cache = new ResolutionCache();
		if (mode != EvaluationMode.DYNAMIC_TYPING || parseResult.hasSyntaxErrors()) {
			RunState analysis = analyse(parseResult, source, thisValue, Policy.analysis(mode), expectation, cache);
			throwIfErrors(parseResult, analysis);
		}
		return execute(parseResult, source, thisValue, variables, expectation, cache);
	}

	/**
	 * Analyses the text and returns a compiled form that can be executed several times
	 */
	public Compiled compile(Source source, Value thisValue, Expectation expectation) throws ParseException {
		ParseResult parseResult = parse(source);
		ResolutionCache cache = new ResolutionCache();
		RunState analysis = analyse(parseResult, source, thisValue, getAnalysisPolicy(settings.getEvaluationMode()), expectation, cache);
		throwIfErrors(parseResult, analysis);
		Class<?> resultType = analysis.resultType;
		Class<?> lambdaResultType = analysis.lambdaResultTypes.get(parseResult.getRoot());
		return new Compiled(parseResult, source, thisValue.getDeclaredType(), expectation, cache, resultType, lambdaResultType, createConstructReport(analysis, ImmutableList.of()));
	}

	/**
	 * Reports the uses of constructs in the text. The text is analysed without side effects. This method cannot throw a
	 * {@link ParseException}, so an abort is thrown as {@link ExecutionAbortedError}.
	 */
	public ConstructReport getConstructs(Source source, Value thisValue, Expectation expectation) {
		try {
			ParseResult parseResult = parse(source);
			RunState analysis = analyse(parseResult, source, thisValue, getAnalysisPolicy(settings.getEvaluationMode()), expectation, new ResolutionCache());
			return createConstructReport(analysis, getSortedErrors(parseResult, analysis));
		} catch (ExecutionAbortedException e) {
			throw (ExecutionAbortedError) e.getCause();
		}
	}

	private static ConstructReport createConstructReport(RunState analysis, List<Diagnostic> errors) {
		return new ConstructReport(ImmutableList.copyOf(analysis.constructUses.values()), errors, analysis.unresolvedUntilRuntime);
	}

	/**
	 * What the analysis of a text depends on: the type of each variable and whether it is final
	 */
	private static Map<String, List<Object>> describe(Variables variables) {
		Map<String, List<Object>> declarations = new TreeMap<>();
		for (String name : variables.getNames()) {
			declarations.put(name, Arrays.asList(variables.getJavaType(name), variables.isFinal(name) ? "final" : "not final"));
		}
		return declarations;
	}

	public final class Compiled
	{
		private final ParseResult				parseResult;
		private final Source					source;
		private final JavaType					thisType;
		private final Expectation				expectation;
		private final ResolutionCache			cache;
		@Nullable
		private final Class<?>					resultType;
		@Nullable
		private final Class<?>					lambdaResultType;
		private final ConstructReport			constructs;
		private final Map<String, List<Object>>	variableDeclarations	= describe(variables);

		Compiled(ParseResult parseResult, Source source, JavaType thisType, Expectation expectation, ResolutionCache cache, @Nullable Class<?> resultType, @Nullable Class<?> lambdaResultType, ConstructReport constructs) {
			this.parseResult = parseResult;
			this.source = source;
			this.thisType = thisType;
			this.expectation = expectation;
			this.cache = cache;
			this.resultType = resultType;
			this.lambdaResultType = lambdaResultType;
			this.constructs = constructs;
		}

		/**
		 * {@code this} keeps the type the text has been compiled for. Otherwise, the execution could select other overloads
		 * than the analysis, whose accesses {@link #getConstructs()} reports.
		 *
		 * @param otherVariables	{@code null} for the variables of the parser
		 * @throws IllegalArgumentException if {@code thisObject} does not have that type or if {@code otherVariables} are
		 * declared differently
		 */
		@Nullable
		public Object execute(@Nullable Object thisObject, @Nullable Variables otherVariables) throws ParseException {
			Class<?> thisClass = thisType.toClass();
			if (thisObject != null && thisClass != null && !Primitives.wrap(thisClass).isInstance(thisObject)) {
				throw new IllegalArgumentException("The text has been compiled for '" + thisType.getName() + "', but 'this' is a '" + thisObject.getClass().getName() + "'");
			}
			if (otherVariables != null && !describe(otherVariables).equals(variableDeclarations)) {
				throw new IllegalArgumentException("The text has been compiled for other variables: expected " + variableDeclarations + ", but got " + describe(otherVariables));
			}
			Variables variables = otherVariables != null ? otherVariables : Interpreter.this.variables;
			return Interpreter.this.execute(parseResult, source, Value.of(thisObject, thisType), variables, expectation, cache);
		}

		@Nullable
		public Class<?> getResultType() {
			return resultType;
		}

		@Nullable
		public Class<?> getLambdaResultType() {
			return lambdaResultType;
		}

		public ConstructReport getConstructs() {
			return constructs;
		}
	}

	/*
	 * Code completion
	 */
	public List<CodeCompletion> complete(Source source, int caretPosition, Value thisValue, Expectation expectation) throws ParseException {
		checkCaretPosition(source.text, caretPosition);
		ParseResult parseResult = parse(source, caretPosition);
		Node target = findCompletionTarget(parseResult.getRoot(), caretPosition);
		Signals.CompletionFound result = runForCompletion(parseResult, source, thisValue, expectation, target, caretPosition, null, -1);
		return result == null ? ImmutableList.of() : result.completions;
	}

	public Optional<ExecutableArgumentInfo> getExecutableArgumentInfo(Source source, int caretPosition, Value thisValue, Expectation expectation) throws ParseException {
		checkCaretPosition(source.text, caretPosition);
		ParseResult parseResult = parse(source);
		Node call = null;
		int argumentIndex = -1;
		for (Node node : Nodes.getPathAt(parseResult.getRoot(), caretPosition)) {
			List<Node> arguments = getArguments(node);
			if (arguments == null) {
				// no call
				continue;
			}
			int openingParenthesis = getOpeningParenthesis(node, source.text);
			if (openingParenthesis >= 0 && openingParenthesis < caretPosition && (caretPosition < node.getEnd() || !source.text.substring(node.getStart(), node.getEnd()).endsWith(")"))) {
				call = node;
				argumentIndex = getArgumentIndex(arguments, source.text, caretPosition);
			}
		}
		if (call == null) {
			if (parseResult.getSyntaxErrors().stream().anyMatch(error -> error.getMessage().equals(Diagnostics.NESTED_TOO_DEEPLY))) {
				// there is no tree in which a call could be found
				throwIfErrors(source.text, parseResult.getSyntaxErrors());
			}
			return Optional.empty();
		}
		Signals.CompletionFound result = runForCompletion(parseResult, source, thisValue, expectation, null, caretPosition, call, argumentIndex);
		return result == null ? Optional.empty() : Optional.ofNullable(result.executableArgumentInfo);
	}

	@Nullable
	private static List<Node> getArguments(Node node) {
		if (node instanceof MethodCallNode) {
			return ((MethodCallNode) node).getArguments();
		}
		if (node instanceof NewObjectNode) {
			return ((NewObjectNode) node).getArguments();
		}
		return null;
	}

	private static int getOpeningParenthesis(Node node, String text) {
		int nameEnd = node instanceof MethodCallNode
			? ((MethodCallNode) node).getName().getEnd()
			: ((NewObjectNode) node).getType().getEnd();
		int index = text.indexOf('(', nameEnd);
		return index >= 0 && index < node.getEnd() ? index : -1;
	}

	private static int getArgumentIndex(List<Node> arguments, String text, int caretPosition) {
		int index = 0;
		for (int i = 0; i < arguments.size(); i++) {
			int argumentEnd = arguments.get(i).getEnd();
			int limit = i + 1 < arguments.size() ? Math.min(arguments.get(i + 1).getStart(), caretPosition) : caretPosition;
			if (argumentEnd <= limit && text.substring(argumentEnd, Math.max(argumentEnd, limit)).contains(",")) {
				index = i + 1;
			}
		}
		return index;
	}

	/**
	 * Returns the innermost node at the caret for which completion providers are registered. An error node is only something to
	 * complete if it is empty; otherwise, the text could not be parsed at all.
	 */
	@Nullable
	private Node findCompletionTarget(Node root, int caretPosition) {
		List<Node> path = Nodes.getPathAt(root, caretPosition);
		for (int i = path.size() - 1; i >= 0; i--) {
			Node node = path.get(i);
			boolean isUnparsedText = node instanceof ErrorNode && node.getStart() < node.getEnd();
			if (config.hasCompletionProvider(node.getClass()) && !isUnparsedText) {
				return node;
			}
		}
		return null;
	}

	/**
	 * Runs the analysis until the completion target (or the requested argument) is reached. If it is not
	 * reached, then errors before the caret are reported.
	 */
	@Nullable
	private Signals.CompletionFound runForCompletion(ParseResult parseResult, Source source, Value thisValue, Expectation expectation, @Nullable Node target, int caretPosition, @Nullable Node argumentInfoCall, int argumentInfoIndex) throws ParseException {
		Policy policy = Policy.completion(settings.getEvaluationMode());
		return run(source.text, new ResolutionCache(), thisValue.getDeclaredClass(), true, false, parseResult.getRoot(), target, caretPosition, run -> {
			run.argumentInfoCall = argumentInfoCall;
			run.argumentInfoIndex = argumentInfoIndex;
			try {
				runTolerant(run, policy, parseResult.getRoot(), source, thisValue, expectation);
			} catch (Signals.CompletionFound found) {
				return found;
			} catch (Signals.CompletionFailed failed) {
				throwCompletionError(source.text, failed);
			}
			List<Diagnostic> diagnostics = new ArrayList<>(parseResult.getSyntaxErrors());
			diagnostics.addAll(run.diagnostics);
			diagnostics.removeIf(diagnostic -> diagnostic.getStart() >= caretPosition || diagnostic.isIncomplete());
			throwIfErrors(source.text, diagnostics);
			return null;
		});
	}

	/*
	 * Runs
	 */
	@FunctionalInterface
	private interface RunBody<T, E extends Exception>
	{
		T run(RunState run) throws E;
	}

	/**
	 * Executes a run over the tree. All runs of the interpreter start here, so each of them gets a guard that ends with it.
	 */
	private <T, E extends Exception> T run(String text, ResolutionCache cache, @Nullable Class<?> thisClass, boolean tolerant, boolean collectConstructUses, Node root, @Nullable Node completionTarget, int caretPosition, RunBody<T, E> body) throws E {
		return RunGuard.run(settings.getTimeout(), guard ->
			body.run(new RunState(config, settings, guard, text, cache, thisClass, tolerant, collectConstructUses, root, completionTarget, caretPosition)));
	}

	private RunState analyse(ParseResult parseResult, Source source, Value thisValue, Policy policy, Expectation expectation, ResolutionCache cache) throws ExecutionAbortedException {
		return run(source.text, cache, thisValue.getDeclaredClass(), true, true, parseResult.getRoot(), null, -1, run -> {
			runTolerant(run, policy, parseResult.getRoot(), source, thisValue, expectation);
			return run;
		});
	}

	/**
	 * Runs over the tree and records errors instead of throwing them. Only an abort is thrown.
	 */
	private void runTolerant(RunState run, Policy policy, Node root, Source source, Value thisValue, Expectation expectation) throws ExecutionAbortedException {
		// code completion does not care whether the whole expression is void, e.g. for "method()"
		boolean completionRun = run.caretPosition >= 0;
		try {
			Context ctx = createRootContext(run, policy, thisValue, variables);
			Value result = source.code || completionRun ? ctx.evaluate(root, expectation) : evaluateExpression(ctx, root, expectation);
			if (!source.code && result.getKind() == Value.Kind.OBJECT) {
				run.resultType = ctx.getEffectiveType(result).toClass();
			} else if (!source.code && result.getKind() == Value.Kind.VOID) {
				run.resultType = void.class;
			}
		} catch (Signals.SyntaxErrorReached | Signals.UnresolvableUntilRuntime e) {
			// syntax errors have been reported by the parser
		} catch (NodeException e) {
			record(run, e);
		} catch (Signals.ScriptException e) {
			abortIfInterrupted(run, e);
			run.addDiagnostic(Diagnostic.evaluationError(e.node.getStart(), e.node.getEnd(), Signals.describe(e.getThrown()), e.getThrown()));
		} catch (StackOverflowError e) {
			run.addDiagnostic(Diagnostic.syntaxError(root.getStart(), root.getEnd(), Diagnostics.NESTED_TOO_DEEPLY, false));
		} catch (ExecutionAbortedError e) {
			throw new ExecutionAbortedException(e);
		}
	}

	@Nullable
	private Object execute(ParseResult parseResult, Source source, Value thisValue, Variables variables, Expectation expectation, ResolutionCache cache) throws ParseException {
		Node root = parseResult.getRoot();
		return run(source.text, cache, thisValue.getDeclaredClass(), false, false, root, null, -1, run -> {
			try {
				Context ctx = createRootContext(run, Policy.execution(settings.getEvaluationMode()), thisValue, variables);
				Value result = evaluateRoot(ctx, root, source, expectation);
				return result.getKind() == Value.Kind.OBJECT ? result.getObject() : null;
			} catch (Signals.ScriptException e) {
				abortIfInterrupted(run, e);
				Throwable thrown = e.getThrown();
				Diagnostic error = Diagnostic.evaluationError(e.node.getStart(), e.node.getEnd(), Signals.describe(thrown), thrown);
				throw new EvaluationException(source.text, error.getStart(), error.getMessage(), thrown, ImmutableList.of(error));
			} catch (NodeException e) {
				throw toParseException(source.text, e);
			} catch (StackOverflowError e) {
				// only possible if the analysis has been skipped (dynamic typing) or had more stack left
				throw new EvaluationException(source.text, root.getStart(), Diagnostics.NESTED_TOO_DEEPLY, e);
			} catch (ExecutionAbortedError e) {
				throw new ExecutionAbortedException(e);
			}
		});
	}

	/**
	 * A void call such as {@code device.start()} is a valid text without result, unless a certain type is expected
	 */
	private static Value evaluateExpression(Context ctx, Node root, Expectation expectation) {
		Value value = ctx.evaluate(root, expectation);
		return value.getKind() == Value.Kind.VOID && expectation == Expectation.NONE ? value : ctx.checkIsObject(root, value);
	}

	private static Value evaluateRoot(Context ctx, Node root, Source source, Expectation expectation) {
		try {
			return source.code ? ctx.evaluate(root, expectation) : evaluateExpression(ctx, root, expectation);
		} catch (Signals.ReturnSignal returnSignal) {
			return returnSignal.value;
		} finally {
			// an abort or a denied access replaces any result or exception, in case the called code has swallowed it
			ctx.guard.checkTimeout(ctx.run.text, root);
		}
	}

	/**
	 * An {@link InterruptedException} thrown by called code clears the interrupt flag, which
	 * {@link Signals.ScriptException} sets again. Then the run has been cancelled, which is no failure of the script.
	 */
	private static void abortIfInterrupted(RunState run, Signals.ScriptException e) {
		if (e.getThrown() instanceof InterruptedException) {
			run.guard.step(run.text, e.node);
		}
	}

	private static Context createRootContext(RunState run, Policy policy, Value thisValue, Variables variables) {
		Scope<LocalVariable> scope = new Scope<>();
		for (String name : variables.getNames()) {
			scope.declare(name, LocalVariable.userVariable(name, variables, policy.executeSideEffects));
		}
		// the code gets its own scope so that its variables may shadow the user variables, but not each other
		return new Context(run, run.guard, policy, scope.createChild(), thisValue, Expectation.NONE, JumpTargets.SCRIPT);
	}

	/**
	 * Zenodot 1 threw an {@link IllegalStateException} for an invalid caret position; this is kept.
	 */
	private static void checkCaretPosition(String text, int caretPosition) {
		if (caretPosition < 0 || caretPosition > text.length()) {
			throw new IllegalStateException("Invalid caret position " + caretPosition + " for a text of length " + text.length());
		}
	}

	private static void throwCompletionError(String text, Signals.CompletionFailed failed) throws ParseException {
		throw toParseException(text, failed.error);
	}

	static void record(RunState run, NodeException e) {
		if (e instanceof Signals.SyntaxErrorReached) {
			return;
		}
		run.addDiagnostic(toDiagnostic(e));
	}

	/**
	 * A blocked access is an evaluation error, everything else is a semantic error.
	 */
	private static Diagnostic toDiagnostic(NodeException e) {
		Node node = e.getNode();
		return e instanceof Signals.AccessDenied
			? Diagnostic.evaluationError(node.getStart(), node.getEnd(), e.getMessage(), e.getCause())
			: Diagnostic.semanticError(node.getStart(), node.getEnd(), e.getMessage());
	}

	/**
	 * Converts an error raised by a node handler
	 */
	static ParseException toParseException(String text, NodeException e) {
		Diagnostic error = toDiagnostic(e);
		List<Diagnostic> errors = ImmutableList.of(error);
		return error.getKind() == Diagnostic.Kind.EVALUATION
			? new EvaluationException(text, error.getStart(), error.getMessage(), e.getCause(), errors)
			: new SemanticException(text, error.getStart(), error.getMessage(), e.getCause(), errors);
	}

	private static void throwIfErrors(ParseResult parseResult, RunState run) throws ParseException {
		throwIfErrors(parseResult.getText(), getSortedErrors(parseResult, run));
	}

	private static List<Diagnostic> getSortedErrors(ParseResult parseResult, RunState run) {
		List<Diagnostic> errors = new ArrayList<>(parseResult.getSyntaxErrors());
		errors.addAll(run.diagnostics);
		errors.sort(Diagnostics.REPORTING_ORDER);
		return errors;
	}

	/**
	 * Throws the exception for the reported diagnostic (the one that starts furthest left) if there is any. The
	 * exception lists all diagnostics.
	 */
	private static void throwIfErrors(String text, List<Diagnostic> diagnostics) throws ParseException {
		if (diagnostics.isEmpty()) {
			return;
		}
		List<Diagnostic> errors = new ArrayList<>(diagnostics);
		errors.sort(Diagnostics.REPORTING_ORDER);
		Diagnostic reported = errors.get(0);
		int position = reported.getStart();
		String message = reported.getMessage();
		switch (reported.getKind()) {
			case SYNTAX:
				throw new SyntaxException(text, position, message, null, errors);
			case SEMANTIC:
				throw new SemanticException(text, position, message, null, errors);
			default:
				throw new EvaluationException(text, position, message, reported.getCause(), errors);
		}
	}

	/*
	 * Class and package names
	 */

	/**
	 * Resolves a qualified class name (if {@code packagesOnly} is false) or a package name. Returns the
	 * class or the package name.
	 */
	public Object resolveName(String text, boolean packagesOnly) throws ParseException {
		ParseResult parseResult = parse(new Source(text, false));
		throwIfErrors(parseResult.getText(), parseResult.getSyntaxErrors());
		TypeNode typeNode = toQualifiedName(parseResult, text, packagesOnly);
		return run(text, new ResolutionCache(), null, false, false, parseResult.getRoot(), null, -1, run -> {
			try {
				Context ctx = createRootContext(run, Policy.TYPES_ONLY, thisType(JavaTypes.OBJECT), variables);
				return resolveQualifiedName(ctx, typeNode, packagesOnly);
			} catch (NodeException e) {
				throw toParseException(text, e);
			}
		});
	}

	public List<CodeCompletion> completeName(String text, int caretPosition, boolean packagesOnly) throws ParseException {
		checkCaretPosition(text, caretPosition);
		ParseResult parseResult = parse(new Source(text, false));
		TypeNode typeNode = toQualifiedName(parseResult, text, packagesOnly);
		Node target = findNamePart(typeNode, caretPosition);
		return run(text, new ResolutionCache(), null, true, false, parseResult.getRoot(), target, caretPosition, run -> {
			try {
				Context ctx = createRootContext(run, Policy.TYPES_ONLY, thisType(JavaTypes.OBJECT), variables);
				resolveQualifiedName(ctx, typeNode, packagesOnly);
			} catch (Signals.CompletionFound found) {
				return found.completions;
			} catch (Signals.CompletionFailed failed) {
				throwCompletionError(text, failed);
			} catch (NodeException e) {
				record(run, e);
			}
			List<Diagnostic> diagnostics = new ArrayList<>(parseResult.getSyntaxErrors());
			diagnostics.addAll(run.diagnostics);
			diagnostics.removeIf(diagnostic -> diagnostic.getStart() >= caretPosition || diagnostic.isIncomplete());
			throwIfErrors(text, diagnostics);
			return ImmutableList.of();
		});
	}

	@Nullable
	private static Node findNamePart(TypeNode typeNode, int caretPosition) {
		Node result = null;
		for (NameNode namePart : typeNode.getNameParts()) {
			if (Nodes.contains(namePart, caretPosition)) {
				result = namePart;
			}
		}
		return result;
	}

	private static TypeNode toQualifiedName(ParseResult parseResult, String text, boolean packagesOnly) throws ParseException {
		TypeNode typeNode = JavaGrammar.toTypeNode(parseResult.getRoot(), 0);
		if (typeNode == null) {
			throw new SyntaxException(text, 0, packagesOnly ? "Expected a package name" : "Expected a class name", null);
		}
		return typeNode;
	}

	private static Object resolveQualifiedName(Context ctx, TypeNode typeNode, boolean packagesOnly) {
		if (!packagesOnly) {
			return Types.resolve(ctx, typeNode).toClass();
		}
		String packageName = null;
		for (NameNode namePart : typeNode.getNameParts()) {
			Value qualifier = packageName == null ? null : Value.ofPackage(packageName);
			ctx.completeIfTarget(namePart, qualifier, Expectation.NONE, CompletionRequest.NameContext.PACKAGE);
			packageName = packageName == null ? namePart.getName() : packageName + "." + namePart.getName();
			if (!ClassDataProvider.packageExists(packageName)) {
				throw ctx.error(namePart, "Unknown package '" + packageName + "'");
			}
		}
		return packageName;
	}
}
