package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;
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
	 * The analysis for mixed typing reports the same message as the execution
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
	}
}
