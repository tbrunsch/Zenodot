package dd.kms.zenodot.tests.compilationTests;

import dd.kms.zenodot.v2.java.api.CompiledExpression;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;

public class PredicateTest
{
	private static final ParserSettings	PARSER_SETTINGS	= ParserSettingsBuilder.create().build();

	public static Collection<Object> getSizes() {
		return Arrays.asList(10, 100, 1000);
	}

	private int size;

	private void init(int size) {
		this.size = size;
	}

	@ParameterizedTest
	@MethodSource("getSizes")
	public void testEvaluatedPredicate(int size) {
		init(size);
		String expression = "this != null && this > 0.5";
		Predicate<Double> javaCompiledPredicate = d -> d != null && d > 0.5;
		Predicate<Double> evaluatedPredicate = d -> Boolean.TRUE.equals(evaluate(expression, d));

		List<Double> values = generateRandomValues();

		testPredicate(values, evaluatedPredicate, javaCompiledPredicate);
	}

	@ParameterizedTest
	@MethodSource("getSizes")
	public void testCompiledPredicate(int size) throws Exception {
		init(size);
		String expression = "this != null && this > 0.5";
		ExpressionParser expressionParser = Parsers.createExpressionParser(PARSER_SETTINGS);
		CompiledExpression compiledExpression = expressionParser.compile(expression, 0.0);
		Predicate<Double> javaCompiledPredicate = d -> d != null && d > 0.5;
		Predicate<Double> compiledPredicate = d -> {
			try {
				return (Boolean) compiledExpression.evaluate(d);
			} catch (Exception e) {
				return false;
			}
		};

		List<Double> values = generateRandomValues();

		testPredicate(values, compiledPredicate, javaCompiledPredicate);
	}

	private static void testPredicate(List<Double> values, Predicate<Double> predicateToTest, Predicate<Double> predicateToCompareWith) {
		for (Double value : values) {
			boolean testResult = predicateToTest.test(value);
			boolean expectedResult = predicateToCompareWith.test(value);
			Assertions.assertEquals(expectedResult, testResult, "Obtained different results for value " + value);
		}
	}

	private static Object evaluate(String expression, Object thisValue) {
		try {
			return Parsers.createExpressionParser(PARSER_SETTINGS).evaluate(expression, thisValue);
		} catch (ParseException e) {
			Assertions.fail("ParseException: " + e.getMessage());
			return null;
		}
	}

	private List<Double> generateRandomValues() {
		List<Double> values = new ArrayList<>(size);
		for (int i = 0; i < size; i++) {
			double randomValue = Math.random();
			values.add(randomValue);
		}
		return values;
	}
}
