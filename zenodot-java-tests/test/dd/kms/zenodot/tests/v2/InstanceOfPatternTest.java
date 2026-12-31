package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Patterns like {@code o instanceof String s} and where their variables are visible (JLS 6.3). The expected results have been
 * checked with javac 17.
 */
public class InstanceOfPatternTest
{
	@Test
	public void testIf() throws ParseException {
		assertResult(3,		"Object o = \"abc\"; if (o instanceof String s) { return s.length(); } return 0;");
		assertResult(0,		"Object o = 5; if (o instanceof String s) { return s.length(); } return 0;");
		assertResult(0,		"Object o = null; if (o instanceof String s) { return 1; } return 0;");
		assertResult("abc",	"Object o = \"abc\"; if (o instanceof final String s) { return s; } return 0;");
		assertResult("x",		"Object o = \"abc\"; if (o instanceof String s) { s = \"x\"; return s; } return 0;");
		// the variable is not visible after the statement, so the name can be used again
		assertResult("abc",	"Object o = \"abc\"; if (o instanceof Integer s) { return s; } if (o instanceof String s) { return s; } return 0;");
		assertResult("a",		"Object o = 5; if (o instanceof String s) { return s; } String s = \"a\"; return s;");
		assertResult(1,		"Object o = java.util.Arrays.asList(\"a\"); if (o instanceof java.util.List<?> l) { return l.size(); } return 0;");
	}

	/**
	 * If only one branch can continue, then the variable is visible after the statement
	 */
	@Test
	public void testAfterIf() throws ParseException {
		assertResult(3,		"Object o = \"abc\"; if (!(o instanceof String s)) { return 0; } return s.length();");
		assertResult(3,		"Object o = \"abc\"; if (!(o instanceof String s) || s.isEmpty()) { return 0; } return s.length();");
		assertResult("a5",	"Object o = \"a\", p = 5; if (!(o instanceof String s && p instanceof Integer t)) { return 0; } return s + t;");
		assertResult(3,		"Object o = \"abc\"; if (o instanceof String s) { } else { return 0; } return s.length();");
		assertResult(3,		"Object o = \"abc\"; if (!(o instanceof String s)) { return 0; } else { } return s.length();");
		assertResult("b",		"for (Object x : new Object[]{1, \"b\"}) { if (!(x instanceof String s)) continue; return s; } return 0;");
		assertResult("abc",	"Object o = \"abc\"; switch (1) { case 1: if (!(o instanceof String s)) { return 0; } return s; default: return 1; }");
		assertResult("abc",	"Object o = \"abc\"; if (!(o instanceof String s)) { return 0; } Supplier<String> f = () -> s; return f.get();");
	}

	@Test
	public void testExpressions() throws ParseException {
		assertResult("abc",	"Object o = \"abc\"; if (o instanceof String s && s.length() == 3) { return s; } return 0;");
		assertResult(true,	"Object o = \"a\"; boolean b = !(o instanceof String s) || s.length() == 1; return b;");
		assertResult(3,		"Object o = \"abc\"; return o instanceof String s ? s.length() : -1;");
		assertResult(-1,		"Object o = 5; return !(o instanceof String s) ? -1 : s.length();");
		assertResult("a",		"Object o = \"a\"; return o instanceof String s && s.length() == 1 ? s : \"none\";");
		assertResult("ab",	"Object o = \"a\", p = \"b\"; if (o instanceof String s && p instanceof String t) { return s + t; } return 0;");
		assertResult("b",		"Object o = \"a\"; if (o instanceof String s && (s = \"b\") != null) { return s; } return 0;");
		assertResult("2b-",	"String r = \"\"; for (Object x : new Object[]{1, \"b\", null}) { r += x instanceof String s ? s : x instanceof Integer i ? i + 1 : \"-\"; } return r;");
		assertResult(4,		"Object o = \"abc\"; return (o instanceof String s ? s.length() : 0) + (o instanceof String s ? 1 : 0);");
	}

	@Test
	public void testLoops() throws ParseException {
		assertResult(3,	"Object o = \"abc\"; while (o instanceof String s) { o = s.length(); } return o;");
		assertResult(6,	"Object o = \"abc\"; while (!(o instanceof Integer i)) { o = 5; } return i + 1;");
		assertResult(3,	"Object o = \"abc\"; for (; o instanceof String s; o = s.length()) { } return o;");
		assertResult(0,	"Object o = \"abc\"; for (int k = 0; !(o instanceof Integer i); k++) { o = k; } return i;");
		assertResult(5,	"Object o = \"abc\"; do { o = 5; } while (!(o instanceof Integer i)); return i;");
	}

	/**
	 * Each execution of a condition creates a new variable, and each execution of a method or lambda has its own ones
	 */
	@Test
	public void testSeveralExecutions() throws ParseException {
		assertResult("ab",	"List<Supplier<String>> l = new ArrayList<>(); for (Object x : new Object[]{\"a\", \"b\"}) { if (x instanceof String s) { l.add(() -> s); } } return l.get(0).get() + l.get(1).get();");
		assertResult(3,		"Function<Object, Integer> f = x -> x instanceof String s ? s.length() : 0; return f.apply(\"abc\");");
		// the inner call evaluates the same condition before the variable of the outer one is read
		assertResult("abc|bc|c|",	"Object f(Object o) { return o instanceof String s && f(s.length() > 1 ? s.substring(1) : null) instanceof String t ? s + \"|\" + t : \"\"; } return f(\"abc\");");
		assertResult("abcbcc",	"String f(Object o) { if (!(o instanceof String s && !f(s.length() > 1 ? s.substring(1) : null).equals(\"-\"))) { return \"\"; } return s + f(s.length() > 1 ? s.substring(1) : null); } return f(\"abc\");");
	}

	@Test
	public void testNotVisible() {
		assertError("Object o = \"abc\"; if (o instanceof String s || s.length() == 3) { return 1; } return 0;",	"'s'");
		assertError("Object o = \"abc\"; if (o instanceof String s) { } return s.length();",						"'s'");
		assertError("Object o = \"abc\"; if (o instanceof String s) { return 0; } else { return s; }",			"'s'");
		assertError("Object o = \"abc\"; if (!(o instanceof String s)) { o = 1; } else { return s; } return s;",	"'s'");
		assertError("Object o = \"abc\"; boolean b = o instanceof String s; return s;",							"'s'");
		assertError("Object o = \"abc\"; while (!(o instanceof Integer i)) { o = 5; if (true) break; } return i;",	"'i'");
		assertError("Object o = \"abc\"; if (o instanceof String s & s.isEmpty()) { return 1; } return 0;",		"'s'");
		assertError("Object o = \"a\"; { if (!(o instanceof String s)) return 0; } return s;",					"'s'");
		assertError("Object o = \"a\"; if ((o instanceof String s) == true) { return s; } return 0;",				"'s'");
	}

	@Test
	public void testErrors() {
		assertError("Object o = \"abc\"; String s = \"a\"; if (o instanceof String s) { return s; } return 0;",		"Variable 's' is already defined");
		assertError("Object o = \"abc\"; if (!(o instanceof String s)) { return 1; } String s = \"a\"; return s;",	"Variable 's' is already defined");
		assertError("Object o = \"abc\"; if (o instanceof var s) { return s; } return 0;",							"var");
		assertError("Object o = \"abc\"; if (o instanceof String s) { return s.foo(); } return 0;",					"Unknown method 'foo'");
	}

	@Test
	public void testCompletion() throws ParseException {
		assertCompletion("substring(int)",	"Object o = \"abc\"; if (o instanceof String s) { s.sub");
		assertCompletion("substring(int)",	"Object o = 5; if (o instanceof String s && s.sub");
		assertCompletion("substring(int)",	"Object o = 5; if (o != null && o instanceof Integer i || o instanceof String s && s.sub");
		assertCompletion("substring(int)",	"Object o = 5; if (o == null && o instanceof String s) { s.sub");
		assertCompletion("substring(int)",	"Object o = \"abc\"; if (!(o instanceof String s)) { return 0; } s.sub");
		assertCompletion("name",				"Object o = \"abc\"; if (o instanceof String name) { return na");
	}

	private static void assertCompletion(String expectedCompletion, String code) throws ParseException {
		for (EvaluationMode mode : EvaluationMode.values()) {
			List<String> completions = createParser(mode).getCompletions(code, code.length(), null).stream().map(CodeCompletion::toString).collect(Collectors.toList());
			assertTrue(completions.contains(expectedCompletion), () -> mode + ": " + code + " " + completions);
		}
	}

	private static void assertResult(Object expectedResult, String code) throws ParseException {
		for (EvaluationMode mode : EvaluationMode.values()) {
			assertEquals(expectedResult, createParser(mode).evaluate(code, null), mode + ": " + code);
		}
	}

	private static void assertError(String code, String expectedMessage) {
		for (EvaluationMode mode : EvaluationMode.values()) {
			SemanticException e = assertThrows(SemanticException.class, () -> createParser(mode).evaluate(code, null), mode + ": " + code);
			assertTrue(e.getMessage().contains(expectedMessage), e.getMessage());
		}
	}

	private static CodeParser createParser(EvaluationMode mode) {
		return Parsers.createCodeParser(ParserSettingsBuilder.create().importPackages("java.util", "java.util.function").evaluationMode(mode).build());
	}
}
