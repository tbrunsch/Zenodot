package dd.kms.zenodot.tests.completionTests;

import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.tests.common.AbstractTest;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Arrays;
import java.util.Collection;

public class NoExceptionTest extends AbstractTest
{
	private static final Object TEST_INSTANCE = new TestClass();

	public static Collection<Object> getTestData() {
		return Arrays.asList(
			" ",
			"",
			"test()",
			" test ( ) ",
			"new int[i]",
			" new  int [ i ] ",
			"new double[]{ d, i }",
			" new  double [ ] {  d ,  i  } ",
			"\"String\" instanceof String",
			"\"String",
			"'a",
			"nul",
			"t"
		);
	}

	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("getTestData")
	public void testNoException(String expression) {
		testInstance = TEST_INSTANCE;
		for (int caretPosition = 0; caretPosition <= expression.length(); caretPosition++) {
			testNoException(expression, caretPosition);
		}
	}

	private void testNoException(String expression, int caretPosition) {
		ParserSettings settings = settingsBuilder.build();
		try {
			ExpressionParser expressionParser = Parsers.createExpressionParserBuilder(settings)
				.variables(variables)
				.createExpressionParser();
			expressionParser.getCompletions(expression, caretPosition, testInstance);
		} catch (Exception e) {
			throw new AssertionError("Exception during code completion for " + expression.substring(0, caretPosition) + "^" + expression.substring(caretPosition) + ": " + e.getMessage(), e);
		}
	}

	private static class TestClass
	{
		private double d = 2.72;
		private int i = 7;

		private String test() { return ""; }
	}
}
