package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Annotations are parsed and ignored. The expected results have been checked with javac 17.
 */
public class AnnotationTest
{
	@Test
	public void testLocalVariables() throws ParseException {
		assertEquals(1, evaluate("@SuppressWarnings(\"unchecked\") int x = 1; return x;"));
		assertEquals(1, evaluate("@Deprecated final int x = 1; return x;"));
		assertEquals(1, evaluate("final @Deprecated int x = 1; return x;"));
		assertEquals(5, evaluate("@Deprecated int x; x = 5; return x;"));
		assertEquals(2, evaluate("@java.lang.SuppressWarnings(value = \"a)\") int x = 1, y = 2; return y;"));
		assertEquals(1, evaluate("for (@Deprecated final int i : new int[]{ 1, 2 }) { return i; } return 0;"));
		assertEquals(0, evaluate("for (@Deprecated int i = 0; ; ) { return i; }"));
		// final still has an effect
		assertThrows(ParseException.class, () -> evaluate("@Deprecated final int x = 1; x = 2;"));
	}

	@Test
	public void testParameters() throws ParseException {
		assertEquals(1, evaluate("try { throw new RuntimeException(); } catch (@Deprecated final RuntimeException e) { return 1; }"));
		assertEquals(2, evaluate("Function<String, Integer> f = (@Deprecated final String s) -> s.length(); return f.apply(\"ab\");"));
		assertEquals(2, evaluate("Function<String, Integer> f = (@SuppressWarnings({ \"a\", \"b\" }) var s) -> s.length(); return f.apply(\"ab\");"));
	}

	@Test
	public void testMethods() throws ParseException {
		assertEquals(3, evaluate("@Deprecated public static int f(@Deprecated int a, final @SuppressWarnings(\"b\") int b) { return a + b; } return f(1, 2);"));
		assertEquals("a", evaluate("@Deprecated String f(@Deprecated String a) { return a; } return f(\"a\");"));
	}

	@Test
	public void testErrors() {
		assertSyntaxError("Expected a variable name, but found '='", "@Deprecated x = 1;");
		assertSyntaxError("Expected a type or a variable name, but found ';'", "@Deprecated ;");
		assertSyntaxError("Expected ')'", "@SuppressWarnings(\"a\" int x = 1;");
	}

	@Test
	public void testCompletion() throws ParseException {
		String code = "@Deprecated String text = \"a\"; text.len";
		assertTrue(createParser().getCompletions(code, code.length()).stream().map(CodeCompletion::toString).anyMatch("length()"::equals));
	}

	private static void assertSyntaxError(String expectedMessage, String code) {
		ParseException e = assertThrows(ParseException.class, () -> evaluate(code), code);
		assertTrue(e.getErrors().stream().anyMatch(error -> error.getMessage().contains(expectedMessage)), e.getErrors()::toString);
	}

	private static Object evaluate(String code) throws ParseException {
		return createParser().evaluate(code);
	}

	private static CodeParser createParser() {
		return Parsers.createCodeParser(ParserSettingsBuilder.create().importPackages("java.util.function").build());
	}
}
