package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.SyntaxException;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Explicit type arguments of calls like {@code Collections.<String>emptyList()}. The expected results have been checked with
 * javac 17.
 */
public class ExplicitTypeArgumentsTest
{
	@Test
	public void testCalls() throws ParseException {
		assertResult(0,			"return Collections.<String>emptyList().size();");
		assertResult("[1, 2]",	"List<Number> l = Arrays.<Number>asList(1, 2); return l.toString();");
		assertResult(Arrays.asList(1, 2),	"return Stream.of(\"a\", \"bb\").<Integer>map(s -> s.length()).collect(Collectors.toList());");
		assertResult("b",		"return Collections.<String>max(Arrays.asList(\"a\", \"b\"));");
		assertResult(1,			"return Collections.<Map<String, List<Integer>>>singletonList(null).size();");
		// a method without type parameters ignores them
		assertResult("abcd",	"return \"abc\".<String>concat(\"d\");");
		// they are used in each iteration
		assertResult(3,			"int n = 0; for (int i = 0; i < 3; i++) { n += Collections.<String>singletonList(\"a\").get(0).length(); } return n;");
	}

	/**
	 * Explicit type arguments determine the types where nothing else does, and take precedence over the arguments
	 */
	@Test
	public void testTypes() throws ParseException {
		assertResult(1,	"return Collections.<String>singletonList(null).stream().map(s -> s == null ? 1 : s.length()).findFirst().get();");
		assertTypeError("return Collections.<String>emptyList().get(0).intValue();",	"intValue");
		assertTypeError("return Collections.emptyList().get(0).length();",				"length");
		assertTypeError("return Stream.of(\"a\").<Object>map(s -> s.length()).findFirst().get().intValue();",	"intValue");
		assertTypeError("return Arrays.<Number>asList(1, 2).get(0).compareTo(1);",		"compareTo");
	}

	@Test
	public void testErrors() {
		assertTypeError("Collections.<String, String>emptyList();",	"Wrong number of type arguments");
		assertTypeError("Collections.<int>emptyList();",				"Type arguments must not be primitive");
		assertTypeError("Collections.<Foo>emptyList();",				"Unknown class 'Foo'");
		assertSyntaxError("Collections.<?>emptyList();",				"Wildcards are not allowed");
		assertSyntaxError("Collections.<>emptyList();",				"Expected type arguments");
		assertSyntaxError("return Collections.<String>emptyList;",	"Expected '('");
		// see Findings.md: like for "l.add(1)" with a List<String>, the arguments are only checked by their classes
		assertDoesNotThrow(() -> createParser(EvaluationMode.STATIC_TYPING).evaluate("Arrays.<String>asList(1, 2); List<String> l = new ArrayList<>(); l.add((Integer) 1);", null));
		assertSyntaxError("Collections.<String>;",						"Expected an identifier");
	}

	@Test
	public void testCompletion() throws ParseException {
		assertCompletion("emptyList()",	"Collections.<String>empty");
		assertCompletion("String (java.lang)",	"Collections.<Strin");
		assertCompletion("length()",	"Collections.<String>emptyList().get(0).len");
	}

	private static void assertCompletion(String expectedCompletion, String code) throws ParseException {
		List<String> completions = createParser(EvaluationMode.STATIC_TYPING).getCompletions(code, code.length(), null).stream().map(CodeCompletion::toString).collect(Collectors.toList());
		assertTrue(completions.contains(expectedCompletion), completions::toString);
	}

	private static void assertResult(Object expectedResult, String code) throws ParseException {
		for (EvaluationMode mode : EvaluationMode.values()) {
			assertEquals(expectedResult, createParser(mode).evaluate(code, null), mode + ": " + code);
		}
	}

	private static void assertTypeError(String code, String expectedMessage) {
		SemanticException e = assertThrows(SemanticException.class, () -> createParser(EvaluationMode.STATIC_TYPING).evaluate(code, null), code);
		assertTrue(e.getMessage().contains(expectedMessage), e.getMessage());
	}

	private static void assertSyntaxError(String code, String expectedMessage) {
		SyntaxException e = assertThrows(SyntaxException.class, () -> createParser(EvaluationMode.STATIC_TYPING).evaluate(code, null), code);
		assertTrue(e.getMessage().contains(expectedMessage), e.getMessage());
	}

	private static CodeParser createParser(EvaluationMode mode) {
		return Parsers.createCodeParser(ParserSettingsBuilder.create().importPackages("java.util", "java.util.stream").evaluationMode(mode).build());
	}
}
