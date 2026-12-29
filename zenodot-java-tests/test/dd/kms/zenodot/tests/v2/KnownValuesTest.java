package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.CompiledExpression;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Arrays;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Mixed and dynamic typing use the current values of fields. They must neither prevent completions nor turn into errors of
 * the text.
 */
public class KnownValuesTest
{
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testCompletionForNull(EvaluationMode mode) throws ParseException {
		ExpressionParser parser = createParser(mode);
		List<String> completions = parser.getCompletions("text.isEm", 9, new TestClass()).stream().map(Object::toString).collect(Collectors.toList());
		assertTrue(completions.stream().anyMatch(completion -> completion.contains("isEmpty")), completions::toString);
		// the literal null has no members
		assertThrows(SemanticException.class, () -> parser.getCompletions("null.", 5, new TestClass()));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testExceptionOfKnownValues(EvaluationMode mode) {
		ExpressionParser parser = createParser(mode);
		assertCause(ArrayIndexOutOfBoundsException.class, "numbers[5]", parser);
		assertCause(NullPointerException.class, "next.next", parser);
		assertCause(NullPointerException.class, "text.length()", parser);
	}

	/**
	 * An analysis cannot know whether an access takes place, so a value that would make it fail is no error
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testAccessesThatDoNotTakePlace(EvaluationMode mode) throws ParseException {
		ExpressionParser parser = createParser(mode);
		assertEquals(false, parser.evaluate("no() && next.yes", new TestClass()));
		assertEquals(false, parser.evaluate("no() && numbers[5] == 1", new TestClass()));
		assertEquals(false, parser.evaluate("no() && yes && unknown", new TestClass()));
		assertEquals(5, parser.evaluate("no() ? length(text::length) : 5", new TestClass()));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testCompile(EvaluationMode mode) throws ParseException {
		ExpressionParser parser = createParser(mode);
		for (String expression : Arrays.asList("next.yes", "numbers[5]", "yes && unknown", "unknown && yes", "length(text::length)", "text.length()")) {
			CompiledExpression compiledExpression = parser.compile(expression, new TestClass());
			assertThrows(EvaluationException.class, () -> compiledExpression.evaluate(new TestClass()), expression);
		}
	}

	/**
	 * Under dynamic typing, completion executes the text before the caret
	 */
	@ParameterizedTest
	@EnumSource(value = EvaluationMode.class, names = "DYNAMIC_TYPING", mode = EnumSource.Mode.EXCLUDE)
	public void testCompletionAfterFailingAccess(EvaluationMode mode) throws ParseException {
		for (String prefix : Arrays.asList("next.next.", "next.next.next.", "numbers[5] + this.", "yes && unknown && this.", "unknown && this.", "yes && unknown || this.")) {
			String expression = prefix + "nex";
			List<CodeCompletion> completions = createParser(mode).getCompletions(expression, expression.length(), new TestClass());
			assertTrue(completions.stream().anyMatch(completion -> completion.getTextToInsert().equals("next")), () -> expression + ": " + completions);
		}
	}

	@Test
	public void testCompletionInCode() throws ParseException {
		String code = "if (yes && unknown) { text.isEm";
		List<CodeCompletion> completions = Parsers.createCodeParser(ParserSettingsBuilder.create().build()).getCompletions(code, code.length(), new TestClass());
		assertTrue(completions.stream().anyMatch(completion -> completion.getTextToInsert().contains("isEmpty")), completions::toString);
	}

	/**
	 * The message is the same in all modes
	 */
	@Test
	public void testMessage() {
		TestClass testInstance = new TestClass();
		String staticMessage = assertThrows(EvaluationException.class, () -> createParser(EvaluationMode.STATIC_TYPING).evaluate("numbers[5]", testInstance)).getMessage();
		String mixedMessage = assertThrows(EvaluationException.class, () -> createParser(EvaluationMode.MIXED).evaluate("numbers[5]", testInstance)).getMessage();
		assertEquals(staticMessage, mixedMessage);
	}

	private static void assertCause(Class<? extends Exception> expectedCause, String expression, ExpressionParser parser) {
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate(expression, new TestClass()));
		assertInstanceOf(expectedCause, e.getCause());
	}

	private static ExpressionParser createParser(EvaluationMode mode) {
		return Parsers.createExpressionParser(ParserSettingsBuilder.create().evaluationMode(mode).build());
	}

	public static class TestClass
	{
		public final String		text	= null;
		public final TestClass	next	= null;
		public final int[]		numbers	= { 1, 2 };
		public final boolean	yes		= true;
		public final Boolean	unknown	= null;

		public boolean no() {
			return false;
		}

		public int length(IntSupplier supplier) {
			return supplier.getAsInt();
		}
	}
}
