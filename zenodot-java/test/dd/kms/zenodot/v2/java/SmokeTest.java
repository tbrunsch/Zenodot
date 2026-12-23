package dd.kms.zenodot.v2.java;

import dd.kms.zenodot.v2.java.api.*;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

public class SmokeTest
{
	public int		field	= 7;
	public String	text	= "abc";

	public int twice(int x) {
		return 2 * x;
	}

	private ExpressionParser parser(EvaluationMode mode) {
		return Parsers.createExpressionParser(ParserSettingsBuilder.create().evaluationMode(mode).build());
	}

	@Test
	public void testEvaluation() throws ParseException {
		for (EvaluationMode mode : EvaluationMode.values()) {
			ExpressionParser parser = parser(mode);
			assertEquals(7, parser.evaluate("field", this));
			assertEquals(14, parser.evaluate("twice(field)", this));
			assertEquals(3, parser.evaluate("text.length()", this));
			assertEquals("abc7", parser.evaluate("text + field", this));
			assertEquals(true, parser.evaluate("field > 3 && text != null", this));
			assertEquals(5, parser.evaluate("field > 3 ? 5 : 6", this));
			assertEquals(Integer.MAX_VALUE, parser.evaluate("Integer.MAX_VALUE", this));
			assertEquals(3, parser.evaluate("new int[]{1, 2, 3}.length", this));
			assertEquals(String.class, parser.evaluate("String.class", this));
			assertEquals(2, parser.evaluate("java.util.Arrays.asList(\"a\", \"b\").size()", this));
			// generic types are erased, so the lambda parameter needs an explicit type to call String methods
			assertEquals(2L, parser.evaluate("java.util.stream.Stream.of(\"a\", \"bb\", \"ccc\").filter((String s) -> s.length() > 1).count()", this));
		}
	}

	@Test
	public void testCode() throws ParseException {
		CodeParser codeParser = Parsers.createCodeParser(ParserSettingsBuilder.create().build());
		assertEquals(45, codeParser.evaluate("int sum = 0; for (int i = 0; i < 10; i++) { sum += i; } return sum;", this));
		assertEquals("caught", codeParser.evaluate("try { throw new IllegalStateException(\"x\"); } catch (IllegalStateException e) { return \"caught\"; }", this));
	}

	@Test
	public void testCompletion() throws ParseException {
		ExpressionParser parser = parser(EvaluationMode.MIXED);
		List<String> completions = complete(parser, "fie", 3);
		assertEquals("field", completions.get(0));
		completions = complete(parser, "text.len", 8);
		assertEquals("length()", completions.get(0));
		completions = complete(parser, "twice(fi", 8);
		assertEquals("field", completions.get(0));
	}

	@Test
	public void testErrors() {
		ExpressionParser parser = parser(EvaluationMode.MIXED);
		ParseException e = assertThrows(ParseException.class, () -> parser.evaluate("text.unknown + field.x", this));
		assertEquals(5, e.getPosition(), e.getMessage());
	}

	private List<String> complete(ExpressionParser parser, String text, int caret) throws ParseException {
		return parser.getCompletions(text, caret, this).stream()
			.sorted(Parsers.COMPLETION_COMPARATOR)
			.map(CodeCompletion::getTextToInsert)
			.collect(Collectors.toList());
	}
}
