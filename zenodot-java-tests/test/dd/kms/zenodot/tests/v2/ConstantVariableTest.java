package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Constant variables and constant conditionals (JLS 15.29). The expected results have been checked with javac 17.
 */
public class ConstantVariableTest
{
	@Test
	public void testConstantVariables() throws ParseException {
		assertResult((byte) 5,	"final int x = 5; byte b = x; return b;");
		assertResult((byte) 12,	"final int x = 5; final int y = x + 1; byte b = y * 2; return b;");
		assertResult((byte) 5,	"final var x = 5; byte b = x; return b;");
		assertResult((byte) 5,	"final long x = 5; byte b = (int) x; return b;");
		assertResult((byte) 5,	"final int x = 5; Supplier<Byte> s = () -> x; return s.get();");
		assertResult((byte) 5,	"for (final int x = 5; ; ) { byte b = x; return b; }");
		assertResult((byte) 5,	"final int x = 5; Byte b = x; return b;");
		assertResult((char) 5,	"final byte x = 5; char c = x; return c;");
		assertResult('a',		"final int x = 5; Object o = true ? 'a' : x; return o;");
		assertResult(97,		"int x = 5; Object o = true ? 'a' : x; return o;");
		// equal constant strings are the same object
		assertResult(true,		"final String s = \"a\"; return (s + \"b\") == \"ab\";");
		assertResult(false,	"String s = \"a\"; return (s + \"b\") == \"ab\";");
		assertResult("one",	"final int x = 1; switch (1) { case x: return \"one\"; default: return \"other\"; }");
	}

	@Test
	public void testConstantConditionals() throws ParseException {
		assertResult((byte) 1,	"byte b = true ? 1 : 2; return b;");
		assertResult((byte) 1,	"byte b = true ? 1 : 200; return b;");
		assertResult((byte) 1,	"final boolean c = true; byte b = c ? 1 : 200; return b;");
		assertResult((byte) 3,	"byte b = 1 > 0 ? 3 : 4; return b;");
		assertResult(true,		"final String s = \"a\"; return (true ? s : \"b\") == \"a\";");
	}

	@Test
	public void testNoConstants() {
		String message = "Cannot assign a value of type";
		assertError("int x = 5; byte b = x;",							message);
		assertError("final int x; x = 5; byte b = x;",				message);
		assertError("final int x = 500; byte b = x;",					message);
		assertError("final Integer x = 5; byte b = x;",				message);
		assertError("final long x = 5; byte b = x;",					message);
		assertError("final int[] a = {1}; byte b = a[0];",			message);
		assertError("byte b = false ? 1 : 200;",						message);
		assertError("boolean c = true; byte b = c ? 1 : 2;",			message);
		// a user variable can change between the executions of a script
		assertError("byte b = userVariable;",							message);
		assertError("final int x = 1; switch (1) { case 1: break; case x: break; }",	"Duplicate");
	}

	/**
	 * The type alternates between {@code char} and {@code int}, so that each conditional has to know the value of the inner one
	 */
	@Test
	public void testNestedConditionals() {
		String code = "0";
		for (int i = 0; i < 30; i++) {
			code = "(true ? 'x' : (true ? " + code + " : 100000))";
		}
		String finalCode = "char c = " + code + "; return c;";
		assertTimeoutPreemptively(Duration.ofSeconds(10), () -> assertResult('x', finalCode));
	}

	private static void assertResult(Object expectedResult, String code) throws ParseException {
		for (EvaluationMode mode : EvaluationMode.values()) {
			assertEquals(expectedResult, createParser(mode).evaluate(code, null), mode + ": " + code);
		}
	}

	private static void assertError(String code, String expectedMessage) {
		SemanticException e = assertThrows(SemanticException.class, () -> createParser(EvaluationMode.STATIC_TYPING).evaluate(code, null), code);
		assertTrue(e.getMessage().contains(expectedMessage), e.getMessage());
	}

	private static CodeParser createParser(EvaluationMode mode) {
		return Parsers.createParserBuilder(ParserSettingsBuilder.create()
				.importPackages("java.util.function")
				.evaluationMode(mode)
				.build())
			.variables(Variables.create().createVariable("userVariable", int.class, 5, true))
			.createCodeParser();
	}
}
