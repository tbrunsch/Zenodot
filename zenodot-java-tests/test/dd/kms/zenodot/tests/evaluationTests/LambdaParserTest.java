package dd.kms.zenodot.tests.evaluationTests;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodot.v2.java.api.CompiledLambdaExpression;
import dd.kms.zenodot.v2.java.api.LambdaExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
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

public class LambdaParserTest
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
		final long seed = 1234567890L;
		Random random1 = new Random(seed);
		Random random2 = new Random(seed);

		Supplier<Double> supplier = parseLambda(Supplier.class, "() -> this.nextDouble()", random1);
		for (int i = 0; i < 100; i++) {
			Assertions.assertEquals((Double) random2.nextDouble(), supplier.get());
		}

		try {
			parseLambda(Supplier.class, "() -> System.out.println()");
			Assertions.fail("Lambda cannot be casted to Supplier");
		} catch (ParseException e) {
			/* expected */
		}
	}

	@ParameterizedTest
	@MethodSource("getEvaluationModes")
	public void testConsumer(EvaluationMode evaluationMode) throws Exception {
		init(evaluationMode);
		List<String> tokens = new ArrayList<>();
		Consumer<String> consumer = parseLambda(Consumer.class, "s -> this.add(s)", tokens);
		List<String> expectedTokens = ImmutableList.of("This", " ", "is", " ", "a", " ", "test", ".");
		for (String token : expectedTokens) {
			consumer.accept(token);
		}
		Assertions.assertEquals(expectedTokens, tokens);
	}

	@ParameterizedTest
	@MethodSource("getEvaluationModes")
	public void testFunction(EvaluationMode evaluationMode) throws Exception {
		init(evaluationMode);
		Function<String, Integer> function = parseLambda(Function.class, "t -> ((String) t).length()");
		for (String s : Arrays.asList("abc", "", "x", "0123456789")) {
			Assertions.assertEquals((Integer) s.length(), function.apply(s));
		}
	}

	@ParameterizedTest
	@MethodSource("getEvaluationModes")
	public void testTypedFunction(EvaluationMode evaluationMode) throws Exception {
		init(evaluationMode);
		// no need to cast t to String as in testFunction() because we tell the parser the correct parameter type
		Function<String, Integer> function = parseLambda(Function.class, "t -> t.length()", null, String.class);
		for (String s : Arrays.asList("abc", "", "x", "0123456789")) {
			Assertions.assertEquals((Integer) s.length(), function.apply(s));
		}
	}

	@ParameterizedTest
	@MethodSource("getEvaluationModes")
	public void testComparator(EvaluationMode evaluationMode) throws Exception {
		init(evaluationMode);
		Comparator<Integer> comparator = parseLambda(Comparator.class, "(x, y) -> Integer.compare((int) x, (int) y)");
		for (int i = 0; i < 5; i++) {
			for (int j = 0; j < 5; j++) {
				Assertions.assertEquals(Integer.compare(i, j), comparator.compare(i, j));
			}
		}
	}

	@ParameterizedTest
	@MethodSource("getEvaluationModes")
	public void testTypedComparator(EvaluationMode evaluationMode) throws Exception {
		init(evaluationMode);
		// no need to cast x and y to int as in testComparator() because we tell the parser the correct parameter types
		Comparator<Integer> comparator = parseLambda(Comparator.class, "(x, y) -> Integer.compare(x, y)", null, int.class, int.class);
		for (int i = 0; i < 5; i++) {
			for (int j = 0; j < 5; j++) {
				Assertions.assertEquals(Integer.compare(i, j), comparator.compare(i, j));
			}
		}
	}

	private <T> T parseLambda(Class<T> functionalInterface, String lambdaExpression) throws Exception {
		return parseLambda(functionalInterface, lambdaExpression, null);
	}

	private <T> T parseLambda(Class<T> functionalInterface, String lambdaExpression, Object thisValue, Class<?>... parameterTypes) throws Exception {
		ParserSettings parserSettings = ParserSettingsBuilder.create().evaluationMode(evaluationMode).build();
		LambdaExpressionParser<T> lambdaParser = Parsers.createExpressionParserBuilder(parserSettings).createLambdaParser(functionalInterface, parameterTypes);
		CompiledLambdaExpression<T> compiledExpression = lambdaParser.compile(lambdaExpression, thisValue);
		T result = compiledExpression.evaluate(thisValue);
		Assertions.assertTrue(functionalInterface.isInstance(result), "parsed result must be of type '" + functionalInterface.getName() + "'");
		return result;
	}
}
