package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.JavaParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Completion where nothing has been typed yet. The caret is marked by {@code |}.
 */
public class CompletionPositionTest
{
	private static final ParserSettings	SETTINGS	= ParserSettingsBuilder.create().build();

	@ParameterizedTest
	@ValueSource(strings = {
		"|", "{ | }", "{|}", "int i = 1; |", "int i = 1; | i++;", "/* comment */| next();",
		"return |;", "throw |;", "int i = switch (1) { default: yield |; };", "int i = switch (1) { default: yield |\nnext(); };", "int i = |;", "int i = |\nnext();", "int i = 1 + |;", "String s = (String) |;", "boolean b = true ? | : false;",
		"child(|);", "child(|, 1);", "child(this, |);", "int[] x = { | };", "int[] x = new int[|];", "int[] x = {1}; x[|];",
		"if (|) { }", "if (true) |", "if (true) { | } else { }", "while (true) |;",
		"for (|;;) { }", "for (int i = 0; |;) { }", "for (int i = 0; i < 1; |) { }",
		"Runnable r = () -> { | };", "switch (1) { case 1: | }", "try { | } finally { }", "int f() { | }",
		"next.|;", "next.|\nnext();", "next.|\n;", "Runnable r = this::|\nnext();"
	})
	public void testCode(String text) throws ParseException {
		assertSuggestsNext(Parsers.createCodeParser(SETTINGS), text);
	}

	@ParameterizedTest
	@ValueSource(strings = { "|", " | next", "child(|)", "child(|, 1)", "(|)", "1 + (|)", "(String) |", "(nex|)", "new int[]{1, |}", "1 + | + 1", "next.|.next" })
	public void testExpression(String text) throws ParseException {
		assertSuggestsNext(Parsers.createExpressionParser(SETTINGS), text);
	}

	/**
	 * In comments and literals, after operands, and where a new name is declared
	 */
	@ParameterizedTest
	@ValueSource(strings = { "/* | */ next();", "next(); // |\n next();", "String s = \"|\";", "char c = '|';", "int i = 1 | + 2;", "String | s;", "int i |= 1;", "next |();", "next.next |();", "java.util.List |<String> l = null;", "int |[] x = null;", "int f(int i |, int j) { return i; }", "java.util.function.BinaryOperator<Integer> f = (a |, b) -> a;", "int[] i = new int |[1];" })
	public void testNoSuggestions(String text) throws ParseException {
		assertEquals(0, getCompletions(Parsers.createCodeParser(SETTINGS), text).size());
	}

	/**
	 * {@code instanceof} is also suggested if the text continues after the caret
	 */
	@Test
	public void testIncompleteOperator() throws ParseException {
		for (String text : new String[]{ "next inst|", "(next inst|)", "next inst| && true", "next inst| Item", "child(next inst|, 1)" }) {
			assertEquals(Collections.singletonList("instanceof "), getCompletions(Parsers.createExpressionParser(SETTINGS), text), text);
		}
		for (String text : new String[]{ "return (next inst|);", "boolean b = next inst|;", "if (next inst|) { }" }) {
			assertEquals(Collections.singletonList("instanceof "), getCompletions(Parsers.createCodeParser(SETTINGS), text), text);
		}
	}

	/**
	 * A name in parentheses at the end of a text is only a cast if something is to be completed after it
	 */
	@Test
	public void testParenthesesAtEnd() throws ParseException {
		JavaParser parser = Parsers.createExpressionParser(SETTINGS);
		assertEquals(3, parser.evaluate("1 + (value)", new Item()));
		SemanticException e = assertThrows(SemanticException.class, () -> parser.evaluate("1 + (unknown)", new Item()));
		assertTrue(e.getMessage().contains("Cannot resolve symbol 'unknown'"), e.getMessage());
	}

	private static void assertSuggestsNext(JavaParser parser, String text) throws ParseException {
		List<String> completions = getCompletions(parser, text);
		assertTrue(completions.stream().anyMatch(completion -> completion.startsWith("next")), completions::toString);
	}

	private static List<String> getCompletions(JavaParser parser, String text) throws ParseException {
		int caretPosition = text.indexOf('|');
		String textWithoutCaret = text.substring(0, caretPosition) + text.substring(caretPosition + 1);
		return parser.getCompletions(textWithoutCaret, caretPosition, new Item()).stream().map(Object::toString).collect(Collectors.toList());
	}

	public static class Item
	{
		public final int	value	= 2;
		public Item			next;

		public Item next() {
			return this;
		}

		public Item child(int i) {
			return this;
		}

		public Item child(Item item, int i) {
			return this;
		}
	}
}
