package dd.kms.zenodot.v2.java.api;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.impl.interpreter.Interpreter;

/**
 * A compiled lambda
 */
public final class CompiledLambdaExpression<T> extends CompiledExpression
{
	private final Class<T>	functionalInterface;

	CompiledLambdaExpression(Interpreter.Compiled compiled, Class<T> functionalInterface) {
		super(compiled);
		this.functionalInterface = functionalInterface;
	}

	@Override
	public T evaluate(@Nullable Object thisValue) throws ParseException {
		return functionalInterface.cast(super.evaluate(thisValue));
	}

	@Override
	public T evaluate(@Nullable Object thisValue, Variables variables) throws ParseException {
		return functionalInterface.cast(super.evaluate(thisValue, variables));
	}

	/**
	 * The type of the lambda body: the declared type of the expression, or {@code void} for block bodies
	 */
	@Nullable
	public Class<?> getLambdaResultType() {
		return compiled.getLambdaResultType();
	}
}
