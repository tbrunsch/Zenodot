package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.v2.java.api.CompiledLambdaExpression;
import dd.kms.zenodot.v2.java.api.LambdaExpressionParser;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

public class LambdaResultTypeTest
{
	public static Collection<Object> getEvaluationModes() {
		return Arrays.asList(EvaluationMode.values());
	}

	private EvaluationMode	evaluationMode;

	private void init(EvaluationMode evaluationMode) {
		this.evaluationMode = evaluationMode;
	}

	@ParameterizedTest
	@MethodSource("getEvaluationModes")
	public void testSupplier(EvaluationMode evaluationMode) throws Exception {
		init(evaluationMode);
		Random random = new Random();
		Class<?> lambdaResultType = getLambdaResultType(Supplier.class, "() -> this.nextDouble()", random);
		Assertions.assertEquals(double.class, lambdaResultType);
	}

	@ParameterizedTest
	@MethodSource("getEvaluationModes")
	public void testConsumer(EvaluationMode evaluationMode) throws Exception {
		init(evaluationMode);
		List<String> tokens = new ArrayList<>();
		Class<?> lambdaResultType = getLambdaResultType(Consumer.class, "s -> this.add(s)", tokens);
		Assertions.assertEquals(void.class, lambdaResultType);
	}

	@ParameterizedTest
	@MethodSource("getEvaluationModes")
	public void testFunction(EvaluationMode evaluationMode) throws Exception {
		init(evaluationMode);
		Class<?> lambdaResultType = getLambdaResultType(Function.class, "t -> ((String) t).length()");
		Assertions.assertEquals(int.class, lambdaResultType);
	}

	@ParameterizedTest
	@MethodSource("getEvaluationModes")
	public void testTypedFunction(EvaluationMode evaluationMode) throws Exception {
		init(evaluationMode);
		// no need to cast t to String as in testFunction() because we tell the parser the correct parameter type
		Class<?> lambdaResultType = getLambdaResultType(Function.class, "t -> t.length()", null, String.class);
		Assertions.assertEquals(int.class, lambdaResultType);
	}

	@ParameterizedTest
	@MethodSource("getEvaluationModes")
	public void testComparator(EvaluationMode evaluationMode) throws Exception {
		init(evaluationMode);
		Class<?> lambdaResultType = getLambdaResultType(Comparator.class, "(x, y) -> Integer.compare((int) x, (int) y)");
		Assertions.assertEquals(int.class, lambdaResultType);
	}

	@ParameterizedTest
	@MethodSource("getEvaluationModes")
	public void testTypedComparator(EvaluationMode evaluationMode) throws Exception {
		init(evaluationMode);
		// no need to cast x and y to int as in testComparator() because we tell the parser the correct parameter types
		Class<?> lambdaResultType = getLambdaResultType(Comparator.class, "(x, y) -> Integer.compare(x, y)", null, int.class, int.class);
		Assertions.assertEquals(int.class, lambdaResultType);
	}

	private Class<?> getLambdaResultType(Class<?> functionalInterface, String lambdaExpression) throws Exception {
		return getLambdaResultType(functionalInterface, lambdaExpression, null);
	}

	private Class<?> getLambdaResultType(Class<?> functionalInterface, String lambdaExpression, Object thisValue, Class<?>... parameterTypes) throws Exception {
		ParserSettings parserSettings = ParserSettingsBuilder.create().evaluationMode(evaluationMode).build();
		LambdaExpressionParser<?> lambdaParser = Parsers.createExpressionParserBuilder(parserSettings).createLambdaParser(functionalInterface, parameterTypes);
		CompiledLambdaExpression<?> compiledExpression = lambdaParser.compile(lambdaExpression, thisValue);
		return compiledExpression.getLambdaResultType();
	}
}
