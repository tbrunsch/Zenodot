package dd.kms.zenodot.v2.java.impl.interpreter;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.eval.Scope;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.nodes.Nodes;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.core.parser.Diagnostic;
import dd.kms.zenodot.v2.core.parser.Diagnostics;
import dd.kms.zenodot.v2.core.parser.ParseResult;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.completion.CompletionRequest;
import dd.kms.zenodot.v2.java.api.eval.Expectation;
import dd.kms.zenodot.v2.java.api.eval.JavaTypes;
import dd.kms.zenodot.v2.java.api.eval.SemanticException;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.result.ExecutableArgumentInfo;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.tags.TaggedConstruct;
import dd.kms.zenodot.v2.java.impl.classes.ClassDataProvider;
import dd.kms.zenodot.v2.java.syntax.JavaGrammar;
import dd.kms.zenodot.v2.java.syntax.nodes.MethodCallNode;
import dd.kms.zenodot.v2.java.syntax.nodes.NewObjectNode;
import dd.kms.zenodot.v2.java.syntax.nodes.TypeNode;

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

	public Interpreter(ParserSettings settings, Variables variables) {
		this.settings = settings;
		this.config = ResolverConfiguration.get(settings);
		this.variables = variables;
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
	 * {@code this} as object or, for compilation, only as type
	 */
	public static Value thisValue(@Nullable Object thisObject) {
		return Value.of(thisObject, JavaTypes.of(thisObject == null ? Object.class : thisObject.getClass()));
	}

	public static Value thisType(Class<?> thisClass) {
		return Value.indeterminate(JavaTypes.of(thisClass));
	}

	ParseResult parse(Source source) {
		return source.code
			? Parser.parseStatements(config.getGrammar(), source.text)
			: Parser.parseExpression(config.getGrammar(), source.text);
	}

	/*
	 * Evaluation
	 */
	@Nullable
	public Object evaluate(Source source, Value thisValue, Expectation expectation) throws ParseException {
		ParseResult parseResult = parse(source);
		EvaluationMode mode = settings.getEvaluationMode();
		if (mode != EvaluationMode.DYNAMIC_TYPING || parseResult.hasSyntaxErrors()) {
			RunState analysis = analyse(parseResult, source, thisValue, Policy.analysis(mode), expectation, new ResolutionCache());
			throwIfErrors(parseResult, analysis.diagnostics);
		}
		return execute(parseResult, source, thisValue, expectation, new ResolutionCache());
	}

	/**
	 * Analyses the text and returns a compiled form that can be executed several times
	 */
	public Compiled compile(Source source, Value thisValue, Expectation expectation) throws ParseException {
		ParseResult parseResult = parse(source);
		EvaluationMode mode = settings.getEvaluationMode();
		Policy policy = mode == EvaluationMode.DYNAMIC_TYPING ? Policy.lenientAnalysis() : Policy.analysis(mode);
		ResolutionCache cache = new ResolutionCache();
		RunState analysis = analyse(parseResult, source, thisValue, policy, expectation, cache);
		throwIfErrors(parseResult, analysis.diagnostics);
		Class<?> resultType = analysis.resultType;
		Class<?> lambdaResultType = analysis.lambdaResultTypes.get(parseResult.getRoot());
		List<TaggedConstruct> taggedConstructs = ImmutableList.copyOf(analysis.taggedConstructs.values());
		return new Compiled(parseResult, source, expectation, cache, resultType, lambdaResultType, taggedConstructs);
	}

	/**
	 * Returns the constructs with tags the text refers to. The text is analysed without side effects.
	 */
	public List<TaggedConstruct> getTaggedConstructs(Source source, Value thisValue) {
		ParseResult parseResult = parse(source);
		RunState analysis = analyse(parseResult, source, thisValue, Policy.analysis(settings.getEvaluationMode()), Expectation.NONE, new ResolutionCache());
		return ImmutableList.copyOf(analysis.taggedConstructs.values());
	}

	public final class Compiled
	{
		private final ParseResult				parseResult;
		private final Source					source;
		private final Expectation				expectation;
		private final ResolutionCache			cache;
		@Nullable
		private final Class<?>					resultType;
		@Nullable
		private final Class<?>					lambdaResultType;
		private final List<TaggedConstruct>		taggedConstructs;

		Compiled(ParseResult parseResult, Source source, Expectation expectation, ResolutionCache cache, @Nullable Class<?> resultType, @Nullable Class<?> lambdaResultType, List<TaggedConstruct> taggedConstructs) {
			this.parseResult = parseResult;
			this.source = source;
			this.expectation = expectation;
			this.cache = cache;
			this.resultType = resultType;
			this.lambdaResultType = lambdaResultType;
			this.taggedConstructs = taggedConstructs;
		}

		@Nullable
		public Object execute(Value thisValue) throws ParseException {
			return Interpreter.this.execute(parseResult, source, thisValue, expectation, cache);
		}

		@Nullable
		public Class<?> getResultType() {
			return resultType;
		}

		@Nullable
		public Class<?> getLambdaResultType() {
			return lambdaResultType;
		}

		public List<TaggedConstruct> getTaggedConstructs() {
			return taggedConstructs;
		}
	}

	/*
	 * Code completion
	 */
	public List<CodeCompletion> complete(Source source, int caretPosition, Value thisValue, Expectation expectation) throws ParseException {
		checkCaretPosition(source.text, caretPosition);
		ParseResult parseResult = parse(source);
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
			int openingParenthesis = getOpeningParenthesis(node, source.text);
			if (arguments != null && openingParenthesis >= 0 && openingParenthesis < caretPosition && (caretPosition < node.getEnd() || !source.text.substring(node.getStart(), node.getEnd()).endsWith(")"))) {
				call = node;
				argumentIndex = getArgumentIndex(arguments, source.text, caretPosition);
			}
		}
		if (call == null) {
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
	 * Returns the innermost node at the caret for which completion providers are registered
	 */
	@Nullable
	private Node findCompletionTarget(Node root, int caretPosition) {
		List<Node> path = Nodes.getPathAt(root, caretPosition);
		for (int i = path.size() - 1; i >= 0; i--) {
			Node node = path.get(i);
			if (config.hasCompletionProvider(node.getClass())) {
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
		RunState run = new RunState(config, settings, source.text, new ResolutionCache(), thisValue.getDeclaredClass(), true, false, parseResult.getRoot(), target, caretPosition);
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
	}

	/*
	 * Runs
	 */
	private RunState analyse(ParseResult parseResult, Source source, Value thisValue, Policy policy, Expectation expectation, ResolutionCache cache) {
		RunState run = new RunState(config, settings, source.text, cache, thisValue.getDeclaredClass(), true, true, parseResult.getRoot(), null, -1);
		runTolerant(run, policy, parseResult.getRoot(), source, thisValue, expectation);
		return run;
	}

	/**
	 * Runs over the tree and records errors instead of throwing them
	 */
	private void runTolerant(RunState run, Policy policy, Node root, Source source, Value thisValue, Expectation expectation) {
		Context ctx = createRootContext(run, policy, thisValue);
		// code completion does not care whether the whole expression is void, e.g. for "method()"
		boolean completionRun = run.caretPosition >= 0;
		try {
			Value result = source.code || completionRun ? ctx.evaluate(root, expectation) : ctx.evaluateObject(root, expectation);
			if (!source.code && result.getKind() == Value.Kind.OBJECT) {
				run.resultType = ctx.getEffectiveType(result).toClass();
			}
		} catch (Signals.SyntaxErrorReached | Signals.UnresolvableUntilRuntime e) {
			// syntax errors have been reported by the parser
		} catch (SemanticException e) {
			record(run, e);
		} catch (Signals.ScriptException e) {
			run.addDiagnostic(Diagnostic.semanticError(e.node.getStart(), e.node.getEnd(), describe(e.getThrown())));
		} catch (Signals.ReturnSignal | Signals.BreakSignal | Signals.ContinueSignal e) {
			// only in execution runs for code completion: the run ends before the target has been reached
		}
	}

	@Nullable
	private Object execute(ParseResult parseResult, Source source, Value thisValue, Expectation expectation, ResolutionCache cache) throws ParseException {
		RunState run = new RunState(config, settings, source.text, cache, thisValue.getDeclaredClass(), false, false, parseResult.getRoot(), null, -1);
		Context ctx = createRootContext(run, Policy.execution(settings.getEvaluationMode()), thisValue);
		Node root = parseResult.getRoot();
		try {
			Value result = source.code ? ctx.evaluate(root, expectation) : ctx.evaluateObject(root, expectation);
			return result.getKind() == Value.Kind.OBJECT ? result.getObject() : null;
		} catch (Signals.ReturnSignal returnSignal) {
			Value result = returnSignal.value;
			return result.getKind() == Value.Kind.OBJECT ? result.getObject() : null;
		} catch (Signals.BreakSignal | Signals.ContinueSignal e) {
			throw new ParseException(source.text, 0, "'break' or 'continue' outside of a loop", null);
		} catch (Signals.ScriptException e) {
			Throwable thrown = e.getThrown();
			throw new ParseException(source.text, e.node.getStart(), describe(thrown), thrown);
		} catch (SemanticException e) {
			throw new ParseException(source.text, e.getNode().getStart(), e.getMessage(), e.getCause());
		}
	}

	private static String describe(Throwable throwable) {
		return "Exception during evaluation: " + throwable;
	}

	private Context createRootContext(RunState run, Policy policy, Value thisValue) {
		Scope<LocalVariable> scope = new Scope<>();
		for (String name : variables.getNames()) {
			Class<?> type = variables.getType(name);
			scope.declare(name, new LocalVariable(name, JavaTypes.of(type), variables.getValue(name), variables.isFinal(name), value -> variables.setValue(name, value)));
		}
		// the code gets its own scope so that its variables may shadow the user variables, but not each other
		return new Context(run, policy, scope.createChild(), thisValue, Expectation.NONE, Expectation.NONE);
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
		Node node = failed.error.getNode();
		throwIfErrors(text, ImmutableList.of(Diagnostic.semanticError(node.getStart(), node.getEnd(), failed.error.getMessage())));
	}

	static void record(RunState run, SemanticException e) {
		if (e instanceof Signals.SyntaxErrorReached) {
			return;
		}
		Node node = e.getNode();
		run.addDiagnostic(Diagnostic.semanticError(node.getStart(), node.getEnd(), e.getMessage()));
	}

	private static void throwIfErrors(ParseResult parseResult, List<Diagnostic> semanticErrors) throws ParseException {
		List<Diagnostic> diagnostics = new ArrayList<>(parseResult.getSyntaxErrors());
		diagnostics.addAll(semanticErrors);
		throwIfErrors(parseResult.getText(), diagnostics);
	}

	private static void throwIfErrors(String text, List<Diagnostic> diagnostics) throws ParseException {
		if (diagnostics.isEmpty()) {
			return;
		}
		Diagnostic reported = Diagnostics.selectReported(diagnostics);
		throw new ParseException(text, reported.getStart(), reported.getMessage(), null);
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
		throwIfErrors(parseResult, Collections.emptyList());
		TypeNode typeNode = toQualifiedName(parseResult, text, packagesOnly);
		RunState run = new RunState(config, settings, text, new ResolutionCache(), null, false, false, parseResult.getRoot(), null, -1);
		Context ctx = createRootContext(run, Policy.TYPES_ONLY, thisType(Object.class));
		try {
			return resolveQualifiedName(ctx, typeNode, packagesOnly);
		} catch (SemanticException e) {
			throw new ParseException(text, e.getNode().getStart(), e.getMessage(), e.getCause());
		}
	}

	public List<CodeCompletion> completeName(String text, int caretPosition, boolean packagesOnly) throws ParseException {
		checkCaretPosition(text, caretPosition);
		ParseResult parseResult = parse(new Source(text, false));
		TypeNode typeNode = toQualifiedName(parseResult, text, packagesOnly);
		Node target = null;
		for (NameNode namePart : typeNode.getNameParts()) {
			if (Nodes.contains(namePart, caretPosition)) {
				target = namePart;
			}
		}
		RunState run = new RunState(config, settings, text, new ResolutionCache(), null, true, false, parseResult.getRoot(), target, caretPosition);
		Context ctx = createRootContext(run, Policy.TYPES_ONLY, thisType(Object.class));
		try {
			resolveQualifiedName(ctx, typeNode, packagesOnly);
		} catch (Signals.CompletionFound found) {
			return found.completions;
		} catch (Signals.CompletionFailed failed) {
			throwCompletionError(text, failed);
		} catch (SemanticException e) {
			record(run, e);
		}
		List<Diagnostic> diagnostics = new ArrayList<>(parseResult.getSyntaxErrors());
		diagnostics.addAll(run.diagnostics);
		diagnostics.removeIf(diagnostic -> diagnostic.getStart() >= caretPosition || diagnostic.isIncomplete());
		throwIfErrors(text, diagnostics);
		return ImmutableList.of();
	}

	private static TypeNode toQualifiedName(ParseResult parseResult, String text, boolean packagesOnly) throws ParseException {
		TypeNode typeNode = JavaGrammar.toTypeNode(parseResult.getRoot(), 0);
		if (typeNode == null) {
			throw new ParseException(text, 0, packagesOnly ? "Expected a package name" : "Expected a class name", null);
		}
		return typeNode;
	}

	private static Object resolveQualifiedName(Context ctx, TypeNode typeNode, boolean packagesOnly) {
		if (!packagesOnly) {
			return Types.resolve(ctx, typeNode);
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
