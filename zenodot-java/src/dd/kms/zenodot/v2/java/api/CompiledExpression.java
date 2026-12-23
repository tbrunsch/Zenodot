package dd.kms.zenodot.v2.java.api;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.api.result.ConstructReport;
import dd.kms.zenodot.v2.java.impl.interpreter.Interpreter;

/**
 * An analysed expression or code that can be evaluated several times, also for different {@code this}
 * objects. Members are resolved once per call site and runtime classes.
 */
public class CompiledExpression
{
	final Interpreter.Compiled	compiled;

	CompiledExpression(Interpreter.Compiled compiled) {
		this.compiled = compiled;
	}

	/**
	 * Returns the type of the expression as determined during compilation, or {@code null} for code
	 */
	@Nullable
	public Class<?> getResultType() {
		return compiled.getResultType();
	}

	@Nullable
	public Object evaluate(@Nullable Object thisValue) throws ParseException {
		return compiled.execute(Interpreter.thisValue(thisValue));
	}

	/**
	 * Evaluates the text with {@code null} as {@code this}
	 */
	@Nullable
	public Object evaluate() throws ParseException {
		return evaluate(null);
	}

	/**
	 * Reports the uses of constructs in the text. The report has no errors, but under dynamic typing it may still be
	 * incomplete (see {@link ConstructReport#isComplete()}).
	 */
	public ConstructReport getConstructs() {
		return compiled.getConstructs();
	}
}
