package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SyntaxException;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Literals that need more than the conversion of their digits. The expected values have been checked with javac 17.
 */
public class LiteralTest
{
	/**
	 * The absolute values of the smallest numbers are only valid as operands of a minus
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testSmallestNumbers(EvaluationMode mode) throws ParseException {
		assertEquals(Integer.MIN_VALUE,		evaluate("-2147483648", mode));
		assertEquals(Integer.MIN_VALUE,		evaluate("- 2_147_483_648", mode));
		assertEquals(Long.MIN_VALUE,		evaluate("-9223372036854775808L", mode));
		assertEquals(Long.MIN_VALUE,		evaluate("-9223372036854775808l", mode));
		assertEquals(-Integer.MAX_VALUE,	evaluate("1 - -2147483648", mode));
		for (String expression : new String[]{ "2147483648", "-(2147483648)", "1 - 2147483648", "-2147483649", "-2147483648L - 9223372036854775808L" }) {
			SyntaxException e = assertThrows(SyntaxException.class, () -> evaluate(expression, mode), expression);
			assertTrue(e.getMessage().contains("out of range"), e.getMessage());
		}
	}

	private static Object evaluate(String expression, EvaluationMode mode) throws ParseException {
		return Parsers.createExpressionParser(ParserSettingsBuilder.create().evaluationMode(mode).build()).evaluate(expression);
	}
}
