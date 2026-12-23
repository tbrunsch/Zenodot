package dd.kms.zenodot.v2.java.api;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.api.eval.Expectation;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.common.ReflectionUtils;
import dd.kms.zenodot.v2.java.impl.interpreter.Interpreter;
import dd.kms.zenodot.v2.java.impl.matching.MatchRatings;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;

import java.lang.reflect.Method;

/**
 * Parses lambdas, e.g. {@code s -> s.length() > 3}, that implement a given functional interface
 */
public final class LambdaExpressionParser<T> extends ExpressionParser
{
	private final Class<T>		functionalInterface;
	@Nullable
	private final Class<?>[]	parameterTypes;

	LambdaExpressionParser(ParserSettings settings, Variables variables, Class<T> functionalInterface, @Nullable Class<?>[] parameterTypes) {
		super(settings, variables);
		Preconditions.checkArgument(ReflectionUtils.isFunctionalInterface(functionalInterface), "Class '" + functionalInterface.getName() + "' is no functional interface");
		if (parameterTypes != null) {
			Method method = ReflectionUtils.getUnimplementedMethods(functionalInterface).get(0);
			Class<?>[] declaredParameterTypes = method.getParameterTypes();
			Preconditions.checkArgument(declaredParameterTypes.length == parameterTypes.length,
				"Wrong number of parameter types for method '" + functionalInterface.getName() + "." + method.getName() + "': " + parameterTypes.length + " instead of " + declaredParameterTypes.length);
			for (int i = 0; i < parameterTypes.length; i++) {
				Preconditions.checkArgument(MatchRatings.isConvertibleTo(parameterTypes[i], declaredParameterTypes[i]),
					"Type of parameter " + i + " (" + parameterTypes[i].getName() + ") of method '" + functionalInterface.getName() + "." + method.getName() + "' is not assignable to the declared type " + declaredParameterTypes[i].getName());
			}
		}
		this.functionalInterface = functionalInterface;
		this.parameterTypes = parameterTypes;
	}

	@Override
	Expectation getExpectation() {
		return new Expectation(ImmutableList.of(JavaTypes.withUnknownArguments(functionalInterface)), null, parameterTypes);
	}

	@Override
	public T evaluate(String expression) throws ParseException {
		return evaluate(expression, null);
	}

	@Override
	public CompiledLambdaExpression<T> compile(String expression) throws ParseException {
		return compile(expression, null);
	}

	@Override
	public T evaluate(String expression, @Nullable Object thisValue) throws ParseException {
		Object result = super.evaluate(expression, thisValue);
		if (!functionalInterface.isInstance(result)) {
			throw new SemanticException(expression, 0, "Expected a lambda implementing '" + functionalInterface.getName() + "'", null);
		}
		return functionalInterface.cast(result);
	}

	@Override
	public CompiledLambdaExpression<T> compile(String expression, @Nullable Object thisValue) throws ParseException {
		return createCompiledLambda(expression, interpreter.compile(source(expression), Interpreter.thisValue(thisValue), getExpectation()));
	}

	@Override
	public CompiledLambdaExpression<T> compileForType(String expression, Class<?> thisType) throws ParseException {
		return compileForType(expression, JavaTypes.withUnknownArguments(thisType));
	}

	@Override
	public CompiledLambdaExpression<T> compileForType(String expression, JavaType thisType) throws ParseException {
		return createCompiledLambda(expression, interpreter.compile(source(expression), Interpreter.thisType(thisType), getExpectation()));
	}

	private CompiledLambdaExpression<T> createCompiledLambda(String expression, Interpreter.Compiled compiled) throws ParseException {
		if (compiled.getLambdaResultType() == null) {
			throw new SemanticException(expression, 0, "Expected a lambda implementing '" + functionalInterface.getName() + "'", null);
		}
		return new CompiledLambdaExpression<>(compiled, functionalInterface);
	}
}
