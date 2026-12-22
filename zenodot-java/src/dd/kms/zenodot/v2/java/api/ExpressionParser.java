package dd.kms.zenodot.v2.java.api;

import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.core.access.Tags;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.api.eval.Expectation;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.result.ExecutableArgumentInfo;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.impl.interpreter.Interpreter;
import dd.kms.zenodot.v2.java.impl.interpreter.ResolverConfiguration;

import java.util.List;
import java.util.Optional;

/**
 * Evaluates, completes and compiles Java expressions and code (statements) in the context of an object
 * referred to by {@code this}.<br>
 * <br>
 * Methods with a parameter {@code thisType} instead of {@code thisValue} analyse the text without knowing
 * the object; under {@link dd.kms.zenodot.v2.java.api.settings.EvaluationMode#MIXED MIXED} and
 * {@link dd.kms.zenodot.v2.java.api.settings.EvaluationMode#DYNAMIC_TYPING DYNAMIC_TYPING} they therefore
 * only use declared types where the object would be needed.
 */
public class ExpressionParser
{
	final ParserSettings	settings;
	final Interpreter		interpreter;

	ExpressionParser(ParserSettings settings, Variables variables) {
		this.settings = settings;
		this.interpreter = new Interpreter(settings, variables);
	}

	Expectation getExpectation() {
		return Expectation.NONE;
	}

	/*
	 * Expressions
	 */
	@Nullable
	public Object evaluate(String expression, @Nullable Object thisValue) throws ParseException {
		return interpreter.evaluate(expression(expression), Interpreter.thisValue(thisValue), getExpectation());
	}

	public List<CodeCompletion> getCompletions(String text, int caretPosition, @Nullable Object thisValue) throws ParseException {
		return interpreter.complete(expression(text), caretPosition, Interpreter.thisValue(thisValue), getExpectation());
	}

	public List<CodeCompletion> getCompletions(String text, int caretPosition, Class<?> thisType) throws ParseException {
		return interpreter.complete(expression(text), caretPosition, Interpreter.thisType(thisType), getExpectation());
	}

	/**
	 * Returns information about the method or constructor whose argument list contains the caret
	 */
	public Optional<ExecutableArgumentInfo> getExecutableArgumentInfo(String expression, int caretPosition, @Nullable Object thisValue) throws ParseException {
		return interpreter.getExecutableArgumentInfo(expression(expression), caretPosition, Interpreter.thisValue(thisValue), getExpectation());
	}

	public Optional<ExecutableArgumentInfo> getExecutableArgumentInfo(String expression, int caretPosition, Class<?> thisType) throws ParseException {
		return interpreter.getExecutableArgumentInfo(expression(expression), caretPosition, Interpreter.thisType(thisType), getExpectation());
	}

	public CompiledExpression compile(String expression, @Nullable Object thisValue) throws ParseException {
		return new CompiledExpression(interpreter.compile(expression(expression), Interpreter.thisValue(thisValue), getExpectation()));
	}

	public CompiledExpression compile(String expression, Class<?> thisType) throws ParseException {
		return new CompiledExpression(interpreter.compile(expression(expression), Interpreter.thisType(thisType), getExpectation()));
	}

	/*
	 * Code
	 */

	/**
	 * Executes statements. Returns the value of the {@code return} statement that ends the execution, or
	 * {@code null}.
	 */
	@Nullable
	public Object execute(String code, @Nullable Object thisValue) throws ParseException {
		return interpreter.evaluate(code(code), Interpreter.thisValue(thisValue), Expectation.NONE);
	}

	public List<CodeCompletion> getCodeCompletions(String code, int caretPosition, @Nullable Object thisValue) throws ParseException {
		return interpreter.complete(code(code), caretPosition, Interpreter.thisValue(thisValue), Expectation.NONE);
	}

	public Optional<ExecutableArgumentInfo> getCodeExecutableArgumentInfo(String code, int caretPosition, @Nullable Object thisValue) throws ParseException {
		return interpreter.getExecutableArgumentInfo(code(code), caretPosition, Interpreter.thisValue(thisValue), Expectation.NONE);
	}

	public CompiledExpression compileCode(String code, @Nullable Object thisValue) throws ParseException {
		return new CompiledExpression(interpreter.compile(code(code), Interpreter.thisValue(thisValue), Expectation.NONE));
	}

	public CompiledExpression compileCode(String code, Class<?> thisType) throws ParseException {
		return new CompiledExpression(interpreter.compile(code(code), Interpreter.thisType(thisType), Expectation.NONE));
	}

	/*
	 * Constructs and tags
	 */

	/**
	 * Returns the uses of constructs in the text, tagged or not, with their source range and tags: packages,
	 * classes, fields, methods, constructors and node classes of extensions. The text is analysed without side
	 * effects. Use {@link CompiledExpression#getConstructs()} to get them together with the compiled form.
	 *
	 * @param code	whether the text consists of statements rather than of an expression
	 */
	public List<ConstructUse> getConstructs(String text, boolean code, @Nullable Object thisValue) {
		return interpreter.getConstructs(code ? code(text) : expression(text), Interpreter.thisValue(thisValue));
	}

	/**
	 * The tags and tag relations of the settings' extensions
	 */
	public Tags getTags() {
		return ResolverConfiguration.get(settings).getTags();
	}

	static Interpreter.Source expression(String text) {
		return new Interpreter.Source(text, false);
	}

	static Interpreter.Source code(String text) {
		return new Interpreter.Source(text, true);
	}

	static Value thisValue(@Nullable Object thisValue) {
		return Interpreter.thisValue(thisValue);
	}
}
