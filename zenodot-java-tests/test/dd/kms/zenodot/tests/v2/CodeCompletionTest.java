package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.common.AccessModifier;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Completions in code, which Zenodot 1 did not support
 */
public class CodeCompletionTest
{
	@Test
	public void testLocalVariables() throws ParseException {
		assertEquals("myCounter",	getFirstCompletion("int myCounter = 0; myC"));
		assertEquals("length()",	getFirstCompletion("String text = \"abc\"; text.len"));
		assertEquals("inner",		getFirstCompletion("for (int inner = 0; inner < 3; inner++) { inn"));
	}

	@Test
	public void testVarArgsMethod() throws ParseException {
		List<String> completions = getCompletions("String.form", new TestClass());
		assertTrue(completions.contains("format(String, Object...)"), completions.toString());
	}

	@Test
	public void testBodiesThatHaveNotRun() throws ParseException {
		// the loop body and the lambda body have not run when the completion is requested
		assertEquals("length()",	getFirstCompletion("for (String s : names) { s.len"));
		assertEquals("length()",	getFirstCompletion("names.forEach((String s) -> s.len"));
		assertEquals("isEmpty()",	getFirstCompletion("while (counter < 0) { names.isEm"));
	}

	@Test
	public void testCompletionHasNoSideEffects() throws ParseException {
		TestClass testInstance = new TestClass();
		getCompletions("counter++; counter = 5; names.isEm", testInstance);
		assertEquals(3, testInstance.counter);
	}

	private static String getFirstCompletion(String code) throws ParseException {
		List<String> completions = getCompletions(code, new TestClass());
		return completions.isEmpty() ? null : completions.get(0);
	}

	private static List<String> getCompletions(String code, TestClass testInstance) throws ParseException {
		CodeParser parser = Parsers.createCodeParser(ParserSettingsBuilder.create()
			.minimumFieldAccessModifier(AccessModifier.PACKAGE_PRIVATE)
			.build());
		List<CodeCompletion> completions = parser.getCompletions(code, code.length(), testInstance);
		return completions.stream()
			.sorted(Parsers.COMPLETION_COMPARATOR)
			.map(CodeCompletion::toString)
			.collect(Collectors.toList());
	}

	static class TestClass
	{
		int				counter	= 3;
		List<String>	names	= java.util.Arrays.asList("a", "b", "c");
	}
}
