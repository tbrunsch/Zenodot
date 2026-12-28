package dd.kms.zenodot.v2.java.api;

import dd.kms.zenodot.v2.core.access.Tags;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.api.eval.Expectation;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.result.ConstructReport;
import dd.kms.zenodot.v2.java.api.result.ExecutableArgumentInfo;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.impl.interpreter.Interpreter;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;

import java.util.List;
import java.util.Optional;

/**
 * The common operations of {@link ExpressionParser} and {@link CodeParser}: evaluate, complete, compile and check a
 * text in the context of an object that the text refers to by {@code this}.<br>
 * <br>
 * Methods without the parameter {@code thisValue} use {@code null}. The methods {@code ...ForType} analyse the text
 * without knowing the object, only its type. Therefore, they use declared types where the object would be needed. If the
 * type is generic, pass a {@link JavaType} such as {@code JavaTypes.parameterized(List.class, Channel.class)}. With a
 * {@code Class}, the type arguments are unknown.<br>
 * <br>
 * A parser has no state besides its {@link Variables}, so several threads can use it at the same time as long as the texts do
 * not assign these variables. Extensions and access listeners are called by the threads that use the parser.
 */
public abstract class JavaParser
{
	final ParserSettings	settings;
	final Interpreter		interpreter;
	private final boolean	code;

	/**
	 * @param code	whether the texts consist of statements rather than of an expression
	 */
	JavaParser(ParserSettings settings, Variables variables, boolean code) {
		this.settings = settings;
		this.interpreter = new Interpreter(settings, variables, code);
		this.code = code;
	}

	Expectation getExpectation() {
		return Expectation.NONE;
	}

	/*
	 * Evaluation
	 */
	/**
	 * Returns the value of the text, or {@code null} if it has none: a call of a void method, or code that ends without
	 * {@code return}
	 */
	@Nullable
	public Object evaluate(String text) throws ParseException {
		return evaluate(text, null);
	}

	@Nullable
	public Object evaluate(String text, @Nullable Object thisValue) throws ParseException {
		return interpreter.evaluate(source(text), Interpreter.thisValue(thisValue), getExpectation());
	}

	/*
	 * Compilation
	 */
	public CompiledExpression compile(String text) throws ParseException {
		return compile(text, null);
	}

	public CompiledExpression compile(String text, @Nullable Object thisValue) throws ParseException {
		return new CompiledExpression(interpreter.compile(source(text), Interpreter.thisValue(thisValue), getExpectation()));
	}

	/**
	 * Compiles a text that will be evaluated for objects of type {@code thisType}
	 */
	public CompiledExpression compileForType(String text, Class<?> thisType) throws ParseException {
		return compileForType(text, JavaTypes.withUnknownArguments(thisType));
	}

	public CompiledExpression compileForType(String text, JavaType thisType) throws ParseException {
		return new CompiledExpression(interpreter.compile(source(text), Interpreter.thisType(thisType), getExpectation()));
	}

	/*
	 * Completion
	 */
	public List<CodeCompletion> getCompletions(String text, int caretPosition) throws ParseException {
		return getCompletions(text, caretPosition, null);
	}

	public List<CodeCompletion> getCompletions(String text, int caretPosition, @Nullable Object thisValue) throws ParseException {
		return interpreter.complete(source(text), caretPosition, Interpreter.thisValue(thisValue), getExpectation());
	}

	public List<CodeCompletion> getCompletionsForType(String text, int caretPosition, Class<?> thisType) throws ParseException {
		return getCompletionsForType(text, caretPosition, JavaTypes.withUnknownArguments(thisType));
	}

	public List<CodeCompletion> getCompletionsForType(String text, int caretPosition, JavaType thisType) throws ParseException {
		return interpreter.complete(source(text), caretPosition, Interpreter.thisType(thisType), getExpectation());
	}

	/**
	 * Returns information about the method or constructor whose argument list contains the caret
	 */
	public Optional<ExecutableArgumentInfo> getExecutableArgumentInfo(String text, int caretPosition) throws ParseException {
		return getExecutableArgumentInfo(text, caretPosition, null);
	}

	public Optional<ExecutableArgumentInfo> getExecutableArgumentInfo(String text, int caretPosition, @Nullable Object thisValue) throws ParseException {
		return interpreter.getExecutableArgumentInfo(source(text), caretPosition, Interpreter.thisValue(thisValue), getExpectation());
	}

	public Optional<ExecutableArgumentInfo> getExecutableArgumentInfoForType(String text, int caretPosition, Class<?> thisType) throws ParseException {
		return getExecutableArgumentInfoForType(text, caretPosition, JavaTypes.withUnknownArguments(thisType));
	}

	public Optional<ExecutableArgumentInfo> getExecutableArgumentInfoForType(String text, int caretPosition, JavaType thisType) throws ParseException {
		return interpreter.getExecutableArgumentInfo(source(text), caretPosition, Interpreter.thisType(thisType), getExpectation());
	}

	/*
	 * Constructs and tags
	 */

	/**
	 * Reports the uses of constructs in the text, tagged or not. The text is analysed without side effects. Errors do
	 * not throw an exception, so that an editor can use the report while the user is typing. A host that checks a
	 * text before evaluating it must also check {@link ConstructReport#isComplete()}, or compile the text, which
	 * throws the errors, and use {@link CompiledExpression#getConstructs()}.
	 *
	 * @throws dd.kms.zenodot.v2.core.eval.ExecutionAbortedError if the timeout has been exceeded or the thread has been interrupted
	 */
	public ConstructReport getConstructs(String text) {
		return getConstructs(text, null);
	}

	/**
	 * See {@link #getConstructs(String)}
	 */
	public ConstructReport getConstructs(String text, @Nullable Object thisValue) {
		return interpreter.getConstructs(source(text), Interpreter.thisValue(thisValue), getExpectation());
	}

	/**
	 * The tags and tag relations of the settings
	 */
	public Tags getTags() {
		return settings.getConfiguration().getTags();
	}

	final Interpreter.Source source(String text) {
		return new Interpreter.Source(text, code);
	}
}
