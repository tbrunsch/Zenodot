package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The parser continues after errors. The reported error is the leftmost one.
 */
public class ErrorReportingTest
{
	private final ExpressionParser	parser	= Parsers.createExpressionParser(ParserSettingsBuilder.create().build());

	@Test
	public void testLeftmostErrorIsReported() {
		// a syntax error at position 13 and a semantic error at position 0
		SemanticException e = assertThrows(SemanticException.class, () -> parser.execute("unknown = 1; int = 2;", null));
		assertEquals(0, e.getPosition(), e.getMessage());
	}

	@Test
	public void testSyntaxErrorAfterSemanticError() {
		SemanticException e = assertThrows(SemanticException.class, () -> parser.evaluate("\"abc\".unknownMethod() + (", null));
		assertEquals(6, e.getPosition(), e.getMessage());
	}

	@Test
	public void testCompletionDespiteEarlierErrors() throws ParseException {
		String code = "unknown = 1; \"abc\".len";
		assertEquals("length()", getFirstCompletion(code, code.length()));
	}

	@Test
	public void testErrorsAfterCaretAreIgnoredDuringCompletion() throws ParseException {
		assertEquals("length()", getFirstCompletion("\"abc\".len; unknown = 1;", 9));
	}

	/**
	 * If the evaluation does not reach the caret because of an error before it, then that error is reported
	 */
	@Test
	public void testErrorsBeforeUnreachedCaretAreReported() {
		SemanticException e = assertThrows(SemanticException.class, () -> parser.getCodeCompletions("unknown.foo(\"abc\".len", 21, null));
		assertEquals(0, e.getPosition(), e.getMessage());
		assertTrue(e.getMessage().contains("unknown"), e.getMessage());
	}

	private String getFirstCompletion(String code, int caretPosition) throws ParseException {
		List<CodeCompletion> completions = new ArrayList<>(parser.getCodeCompletions(code, caretPosition, null));
		completions.sort(Parsers.COMPLETION_COMPARATOR);
		return completions.get(0).toString();
	}
}
