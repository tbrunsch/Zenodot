package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.result.CodeCompletionType;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.common.AccessModifier;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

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

	/**
	 * A keyword is rated like a name: it matches {@code tru} better than the field {@code t}. If nothing has been typed, then
	 * keywords come after the names.
	 */
	@Test
	public void testRatingOfKeywords() throws ParseException {
		assertEquals("true",	getFirstCompletion("return tru"));
		assertEquals("this",	getFirstCompletion("return thi"));
		assertEquals("class",	getFirstCompletion("return String.clas"));
		List<String> completions = getCompletions("return ", new TestClass());
		assertTrue(completions.indexOf("t") < completions.indexOf("true"), completions::toString);
	}

	@Test
	public void testMemberClasses() throws ParseException {
		String prefix = Derived.class.getName().replace('$', '.') + ".";
		CodeParser parser = Parsers.createCodeParser(ParserSettingsBuilder.create().build());
		List<String> completions = parser.getCompletions(prefix, prefix.length()).stream()
			.filter(completion -> completion.getType() == CodeCompletionType.CLASS)
			.map(CodeCompletion::getTextToInsert)
			.sorted()
			.collect(Collectors.toList());
		assertEquals(Arrays.asList("Hidden", "Inherited", "Own"), completions);
		assertEquals("base",	parser.evaluate("return " + prefix + "Inherited.NAME;"));
		assertEquals("derived",	parser.evaluate("return " + prefix + "Hidden.NAME;"));
	}

	@Test
	public void testRegisterTypesInParallel() {
		int count = 1000;
		long numOrdinals = IntStream.range(0, count).parallel()
			.map(i -> CodeCompletionType.register("CodeCompletionTest" + i).ordinal())
			.distinct().count();
		assertEquals(count, numOrdinals);
		assertEquals(count, Arrays.stream(CodeCompletionType.values()).filter(type -> type.toString().startsWith("CodeCompletionTest")).count());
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

	public static class Base
	{
		public static class Inherited
		{
			public static final String	NAME	= "base";
		}

		public static class Hidden
		{
			public static final String	NAME	= "base";
		}
	}

	public static class Derived extends Base
	{
		public static class Own {}

		public static class Hidden
		{
			public static final String	NAME	= "derived";
		}
	}

	static class TestClass
	{
		int				counter	= 3;
		boolean			t		= true;
		List<String>	names	= java.util.Arrays.asList("a", "b", "c");
	}
}
