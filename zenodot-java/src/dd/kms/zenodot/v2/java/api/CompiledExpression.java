package dd.kms.zenodot.v2.java.api;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.api.result.ConstructReport;
import dd.kms.zenodot.v2.java.impl.interpreter.Interpreter;

import java.util.Objects;

/**
 * An analysed expression or code that can be evaluated several times, also for different {@code this}
 * objects. Members are resolved once per call site and runtime classes.<br>
 * <br>
 * Several threads can evaluate it at the same time. If the text assigns variables, or if they have different values per
 * evaluation, then each thread needs its own ones: see {@link #evaluate(Object, Variables)}.
 */
public class CompiledExpression
{
	final Interpreter.Compiled	compiled;

	CompiledExpression(Interpreter.Compiled compiled) {
		this.compiled = compiled;
	}

	/**
	 * Returns the type of the expression as determined during compilation, {@code void.class} for a call of a void method, or
	 * {@code null} for code
	 */
	@Nullable
	public Class<?> getResultType() {
		return compiled.getResultType();
	}

	/**
	 * Evaluates the text with the variables of the parser. Variables created after the text has been compiled are ignored, also if
	 * the text contains their name.
	 *
	 * @throws IllegalArgumentException if {@code thisValue} does not have the type the text has been compiled for
	 */
	@Nullable
	public Object evaluate(@Nullable Object thisValue) throws ParseException {
		return compiled.execute(thisValue, null);
	}

	/**
	 * Evaluates the text with other variables than those of the parser
	 *
	 * @param variables	must contain all variables the parser had when the text was compiled, with the same types and {@code final}
	 *					flags. Additional variables are ignored.
	 * @throws IllegalArgumentException if {@code thisValue} does not have the type the text has been compiled for, or if a
	 * variable is missing or declared differently
	 */
	@Nullable
	public Object evaluate(@Nullable Object thisValue, Variables variables) throws ParseException {
		return compiled.execute(thisValue, Objects.requireNonNull(variables));
	}

	/**
	 * Evaluates the text with {@code null} as {@code this}
	 */
	@Nullable
	public Object evaluate() throws ParseException {
		return evaluate(null);
	}

	/**
	 * Reports the uses of constructs in the text. The report has no errors, but for an expression under dynamic typing it
	 * may still be incomplete (see {@link ConstructReport#isComplete()}).
	 */
	public ConstructReport getConstructs() {
		return compiled.getConstructs();
	}
}
