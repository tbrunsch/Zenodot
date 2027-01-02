package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SyntaxException;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Collections;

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

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testHexadecimalFloatingPointNumbers(EvaluationMode mode) throws ParseException {
		assertEquals(3.0,		evaluate("0x1.8p1", mode));
		assertEquals(0.5f,		evaluate("0x.8p0f", mode));
		assertEquals(0.25,		evaluate("0X1P-2", mode));
		assertEquals(80.0,		evaluate("0xAp+3d", mode));
		assertEquals(2.0,		evaluate("0x1.p1", mode));
		assertEquals(16384.0,	evaluate("0x1_0p1_0", mode));
		assertEquals(1020.0,	evaluate("0xffp2", mode));
		// integers that contain the letters of a suffix
		assertEquals(0x1F,		evaluate("0x1F", mode));
		assertEquals(0x1DL,		evaluate("0x1DL", mode));
		assertThrows(SyntaxException.class, () -> evaluate("0x1.8", mode));
		assertThrows(SyntaxException.class, () -> evaluate("0x1p2000", mode));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testUnderscores(EvaluationMode mode) throws ParseException {
		assertEquals(1000,		evaluate("1__000", mode));
		assertEquals(8,			evaluate("0_10", mode));
		assertEquals(0xF_FL,	evaluate("0xF_FL", mode));
		assertEquals(5,			evaluate("0b1_01", mode));
		assertEquals(10.5e10,	evaluate("1_0.5_0e1_0", mode));
		for (String expression : new String[]{ "1_", "1_L", "1_.5", "1.5_", "1.5_f", "1_e5", "1e5_", "0x_1", "0xF_", "0xF_L", "0x1_p1", "0x1p1_f", "0b_1", "0b1_" }) {
			SyntaxException e = assertThrows(SyntaxException.class, () -> evaluate(expression, mode), expression);
			assertTrue(e.getMessage().contains("An underscore is only allowed between the digits of a number"), e.getMessage());
		}
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testTextBlocks(EvaluationMode mode) throws ParseException {
		assertEquals("a\n  b\n",			evaluate(textBlock("\t\ta", "\t\t  b", "\t\t"), mode));
		assertEquals("a\n  b",				evaluate(textBlock("\t\ta", "\t\t  b"), mode));
		// the closing delimiter is indented less than the text
		assertEquals("  a\nb\n",			evaluate(textBlock("    a", "  b", "  "), mode));
		// a blank line does not count, and trailing whitespace is removed unless it is written as \s
		assertEquals("a\n\nb c d \n",		evaluate(textBlock("\t\ta  ", " ", "\t\tb c \\", "\t\td\\s", "\t\t"), mode));
		assertEquals("say \"\"\"hi\"\"\" \"\"\n\t\\n\n",	evaluate(textBlock("say \\\"\"\"hi\\\"\\\"\\\" \"\"", "\\t\\\\n", ""), mode));
		assertEquals("",					evaluate(textBlock("  "), mode));
		assertEquals("\n\na",				evaluate(textBlock("", "", "a"), mode));
		assertEquals("a\nb",				evaluate("\"\"\" \t\r\n a\r\n b\"\"\"", mode));
		assertEquals("a\nb1",				evaluate(textBlock("a", "b") + " + 1", mode));
		assertEquals(3,						evaluate(textBlock("a", "b") + ".length()", mode));
		// constants are the same object
		assertEquals(true,					evaluate(textBlock("ab") + " == \"a\" + \"b\"", mode));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testInvalidTextBlocks(EvaluationMode mode) {
		assertSyntaxError("must start in a new line", "\"\"\"abc\"\"\"", mode);
		assertSyntaxError("must start in a new line", "\"\"\"abc\nd\"\"\"", mode);
		assertSyntaxError("must start in a new line", "\"\"\"abc\n + 1", mode);
		assertSyntaxError("Missing '\"\"\"'", "\"\"\"\nabc\"", mode);
		assertSyntaxError("Missing '\"\"\"'", "\"\"\"", mode);
		assertSyntaxError("Invalid escape sequence", textBlock("\\q"), mode);
	}

	@Test
	public void testLengthOfErrorMessage() {
		String digits = String.join("", Collections.nCopies(100_000, "9"));
		SyntaxException e = assertThrows(SyntaxException.class, () -> Parsers.createExpressionParser(ParserSettingsBuilder.create().build()).evaluate(digits, null));
		assertTrue(e.getMessage().contains("with 100000 characters"), "Unexpected message");
		assertTrue(e.getMessage().length() < 300, "The message is too long: " + e.getMessage().length());
	}

	private static String textBlock(String... lines) {
		return "\"\"\"\n" + String.join("\n", lines) + "\"\"\"";
	}

	private static void assertSyntaxError(String expectedMessage, String expression, EvaluationMode mode) {
		SyntaxException e = assertThrows(SyntaxException.class, () -> evaluate(expression, mode), expression);
		assertTrue(e.getMessage().contains(expectedMessage), e.getMessage());
		assertEquals(1, e.getErrors().size(), e.getErrors().toString());
	}

	private static Object evaluate(String expression, EvaluationMode mode) throws ParseException {
		return Parsers.createExpressionParser(ParserSettingsBuilder.create().evaluationMode(mode).build()).evaluate(expression);
	}
}
