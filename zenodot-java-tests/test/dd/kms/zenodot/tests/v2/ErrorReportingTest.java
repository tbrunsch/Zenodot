package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.parser.Diagnostic;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.JavaParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.SyntaxException;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The parser continues after errors. The reported error is the leftmost one; the exception lists all errors.
 */
public class ErrorReportingTest
{
	private final CodeParser		parser				= Parsers.createCodeParser(ParserSettingsBuilder.create().build());
	private final ExpressionParser	expressionParser	= Parsers.createExpressionParser(ParserSettingsBuilder.create().build());

	@Test
	public void testLeftmostErrorIsReported() {
		// a syntax error at position 13 and a semantic error at position 0
		SemanticException e = assertThrows(SemanticException.class, () -> parser.evaluate("unknown = 1; int = 2;", null));
		assertEquals(0, e.getPosition(), e.getMessage());
	}

	@Test
	public void testSyntaxErrorAfterSemanticError() {
		SemanticException e = assertThrows(SemanticException.class, () -> expressionParser.evaluate("\"abc\".unknownMethod() + (", null));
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
		SemanticException e = assertThrows(SemanticException.class, () -> parser.getCompletions("unknown.foo(\"abc\".len", 21, null));
		assertEquals(0, e.getPosition(), e.getMessage());
		assertTrue(e.getMessage().contains("unknown"), e.getMessage());
	}

	@Test
	public void testAllErrorsAreListed() {
		String code = "unknown = 1; int n = ; \"abc\".foo();";
		SemanticException e = assertThrows(SemanticException.class, () -> parser.evaluate(code, null));
		List<Diagnostic> errors = e.getErrors();
		assertEquals(Arrays.asList(Diagnostic.Kind.SEMANTIC, Diagnostic.Kind.SYNTAX, Diagnostic.Kind.SEMANTIC), getKinds(errors), errors::toString);
		assertEquals(Arrays.asList(0, code.indexOf(" ;") + 1, code.indexOf("foo")), getStarts(errors), errors::toString);
	}

	/**
	 * A variable whose initializer has an error is declared anyway, with its declared type ({@code length()} only
	 * exists for {@code String}), so that its uses cause no further errors
	 */
	@Test
	public void testNoFollowUpErrorAfterFailedInitializer() {
		String code = "String s = unknown(); int n = s.length();";
		SemanticException e = assertThrows(SemanticException.class, () -> parser.evaluate(code, null));
		assertEquals(Collections.singletonList(code.indexOf("unknown")), getStarts(e.getErrors()), e.getErrors()::toString);
	}

	/**
	 * The variables declared after the failed one in the same statement are declared as well
	 */
	@Test
	public void testNoFollowUpErrorForLaterDeclarators() {
		String code = "String s = unknown(), t = \"abc\"; int n = t.length();";
		SemanticException e = assertThrows(SemanticException.class, () -> parser.evaluate(code, null));
		assertEquals(Collections.singletonList(code.indexOf("unknown")), getStarts(e.getErrors()), e.getErrors()::toString);
	}

	@Test
	public void testExecutionErrorIsListed() {
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate("Object o = null; o.hashCode();", null));
		Diagnostic error = e.getErrors().get(0);
		assertEquals(1, e.getErrors().size(), e.getErrors()::toString);
		assertEquals(Diagnostic.Kind.EVALUATION, error.getKind());
		assertEquals(e.getPosition(), error.getStart());
		assertTrue(error.getEnd() > error.getStart(), error::toString);
		assertInstanceOf(NullPointerException.class, error.getCause());
		assertSame(e.getCause(), error.getCause());
	}

	@Test
	public void testCompletionListsOnlyErrorsBeforeCaret() {
		SemanticException e = assertThrows(SemanticException.class, () -> parser.getCompletions("unknown.foo(\"abc\".len); other = 1;", 21, null));
		assertEquals(Collections.singletonList(0), getStarts(e.getErrors()), e.getErrors()::toString);
	}

	/**
	 * Several expectations at the same token are merged into one error, and the error for skipping that token is
	 * dropped
	 */
	@Test
	public void testSyntaxErrorsAtSameTokenAreMerged() {
		assertSyntaxErrors(") a;", "Expected an expression or ';', but found ')'");
		assertSyntaxErrors("1 instanceof 2;", "Expected a type or ';', but found '2'");
		assertSyntaxErrors("int[] a = new int[", "Expected an expression, ']' or ';'");
	}

	/**
	 * A wrong token in brackets causes no errors in the text after it
	 */
	@Test
	public void testNoFollowUpErrorsAfterWrongTokenInBrackets() {
		assertSyntaxErrors("switch (1 2) { case 1: break; } int i = 1;", "Expected ')', but found '2'");
		assertSyntaxErrors("try { } catch (Exception e f) { } int i = 1;", "Expected ')', but found 'f'");
		assertSyntaxErrors("for (int i = 0; i < 3 4; i++) { }", "Expected ';', but found '4'");
		assertSyntaxErrors("String.valueOf(1 2); int i = 1;", "Expected ',' or ')', but found '2'");
		assertSyntaxErrors("int[] a = { 1 2, 3 }; a[0 1] = 2;", "Expected ',' or '}', but found '2'", "Expected ']', but found '1'");
	}

	/**
	 * The arguments after a wrong token are analyzed, so their errors are reported, too
	 */
	@Test
	public void testArgumentAfterWrongTokenIsAnalyzed() {
		String code = "Math.max(1 2, unknown); int i = 1;";
		ParseException e = assertThrows(ParseException.class, () -> parser.evaluate(code, null));
		assertEquals(Arrays.asList(code.indexOf("2"), code.indexOf("unknown")), getStarts(e.getErrors()), e.getErrors()::toString);
	}

	/**
	 * If the closing bracket is missing, a comma in the next statement does not continue the arguments
	 */
	@Test
	public void testDeclarationAfterMissingClosingBracket() {
		assertSyntaxErrors("String.valueOf(1\nint a = 1, b = 2; a = b;", "Expected ',', ')' or ';', but found 'int'");
	}

	/**
	 * If the closing bracket is missing, the following statements are not skipped
	 */
	@Test
	public void testNothingIsSkippedIfClosingBracketIsMissing() {
		String code = "String.valueOf(1; unknown(2);";
		ParseException e = assertThrows(ParseException.class, () -> parser.evaluate(code, null));
		assertEquals(Arrays.asList(code.indexOf(";"), code.indexOf("unknown")), getStarts(e.getErrors()), e.getErrors()::toString);
	}

	@Test
	public void testCompletionInTextAfterWrongToken() throws ParseException {
		String code = "String.valueOf(1 \"abc\".len);";
		assertEquals("length()", getFirstCompletion(code, code.indexOf(")")));
	}

	/**
	 * A name that the parser found missing gives no semantic error of its own
	 */
	@Test
	public void testNoSemanticErrorForMissingType() {
		ParseException e = assertThrows(ParseException.class, () -> parser.evaluate("1 instanceof 2;", null));
		assertEquals(Collections.singletonList(Diagnostic.Kind.SYNTAX), getKinds(e.getErrors()), e.getErrors()::toString);
	}

	@Test
	public void testMergedSyntaxErrorAfterSemanticError() {
		String code = "unknown = 1; int = 2;";
		SemanticException e = assertThrows(SemanticException.class, () -> parser.evaluate(code, null));
		assertEquals(Collections.singletonList("Expected '.' or 'class', but found '='"), getSyntaxErrorMessages(e), e.getErrors()::toString);
	}

	private void assertSyntaxErrors(String code, String... expectedMessages) {
		ParseException e = assertThrows(ParseException.class, () -> parser.evaluate(code, null));
		assertEquals(Arrays.asList(expectedMessages), getSyntaxErrorMessages(e), e.getErrors()::toString);
	}

	/**
	 * Parser and handlers are recursive. A script must not be able to throw a {@link StackOverflowError} at the host.
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testTooDeeplyNestedText(EvaluationMode mode) {
		int depth = 100_000;
		String parentheses = repeat("(", depth) + "1" + repeat(")", depth);
		String chain = "1" + repeat("+1", depth);
		JavaParser deepParser = Parsers.createExpressionParser(ParserSettingsBuilder.create().evaluationMode(mode).build());
		for (String text : new String[]{ parentheses, chain }) {
			for (ParseException e : new ParseException[]{
				assertThrows(ParseException.class, () -> deepParser.evaluate(text)),
				assertThrows(ParseException.class, () -> deepParser.compile(text)),
				assertThrows(ParseException.class, () -> deepParser.getCompletions(text, text.length())) }) {
				assertTrue(e.getMessage().contains("nested too deeply"), e.getMessage());
			}
			assertFalse(deepParser.getConstructs(text).isComplete());
		}
	}

	@Test
	public void testArgumentInfoInTooDeeplyNestedText() {
		JavaParser parser = Parsers.createExpressionParser(ParserSettingsBuilder.create().build());
		String text = repeat("Math.abs(", 100_000) + "1";
		SyntaxException e = assertThrows(SyntaxException.class, () -> parser.getExecutableArgumentInfo(text, text.length()));
		assertTrue(e.getMessage().contains("nested too deeply"), e.getMessage());
	}

	@Test
	public void testArgumentIndexWithCommaInComment() throws ParseException {
		JavaParser parser = Parsers.createExpressionParser(ParserSettingsBuilder.create().build());
		String text = "Math.max(1 /*,*/ , 2)";
		assertEquals(0, parser.getExecutableArgumentInfo(text, text.indexOf(" ,")).get().getCurrentArgumentIndex());
		assertEquals(1, parser.getExecutableArgumentInfo(text, text.indexOf("2")).get().getCurrentArgumentIndex());
	}

	private static String repeat(String text, int count) {
		return String.join("", Collections.nCopies(count, text));
	}

	@Test
	public void testPositionIsIndependentOfLocale() {
		Locale defaultLocale = Locale.getDefault();
		Locale.setDefault(Locale.GERMANY);
		try {
			String code = repeat(" ", 1234) + "unknown();";
			ParseException e = assertThrows(ParseException.class, () -> parser.evaluate(code));
			assertEquals("Parse exception at position 1234: Unknown method 'unknown'", e.getMessage());
		} finally {
			Locale.setDefault(defaultLocale);
		}
	}

	private static List<String> getSyntaxErrorMessages(ParseException e) {
		return e.getErrors().stream()
			.filter(error -> error.getKind() == Diagnostic.Kind.SYNTAX)
			.map(Diagnostic::getMessage)
			.collect(Collectors.toList());
	}

	private static List<Diagnostic.Kind> getKinds(List<Diagnostic> errors) {
		return errors.stream().map(Diagnostic::getKind).collect(Collectors.toList());
	}

	private static List<Integer> getStarts(List<Diagnostic> errors) {
		return errors.stream().map(Diagnostic::getStart).collect(Collectors.toList());
	}

	private String getFirstCompletion(String code, int caretPosition) throws ParseException {
		List<CodeCompletion> completions = new ArrayList<>(parser.getCompletions(code, caretPosition, null));
		completions.sort(Parsers.COMPLETION_COMPARATOR);
		return completions.get(0).toString();
	}
}
