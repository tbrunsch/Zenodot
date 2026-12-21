package dd.kms.zenodot.tests.completionTests.framework;

import dd.kms.zenodot.tests.common.AbstractTest;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Subclasses provide the test cases with a static method {@code getTestData()}.
 */
public abstract class CompletionTest extends AbstractTest<CompletionTest>
{
	public static List<CodeCompletion> getSortedCompletions(List<CodeCompletion> completions) {
		List<CodeCompletion> sortedCompletions = new ArrayList<>(completions);
		sortedCompletions.sort(Parsers.COMPLETION_COMPARATOR);
		return sortedCompletions;
	}

	private static List<String> extractCompletions(List<CodeCompletion> completions) {
		return getSortedCompletions(completions).stream()
			.map(CodeCompletion::getTextToInsert)
			.collect(Collectors.toList());
	}

	private static String applyCompletion(String expression, CodeCompletion completion) {
		int insertionBegin = completion.getInsertionBegin();
		int insertionEnd = completion.getInsertionEnd();
		String textToInsert = completion.getTextToInsert();
		return expression.substring(0, insertionBegin)
			+ textToInsert
			+ expression.substring(insertionEnd);
	}

	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("getTestData")
	public void testCompletion(TestData testData) {
		testInstance = testData.getTestInstance();
		TestConfigurator testConfigurator = testData.getConfigureSettingsFunction();
		if (testConfigurator != null) {
			testConfigurator.configure(this);
		}
		testData.getTestExecutor().executeTest(this);
	}

	private ExpressionParser createParser() {
		ParserSettings settings = settingsBuilder.build();
		return Parsers.createExpressionParserBuilder(settings)
			.variables(variables)
			.createExpressionParser();
	}

	void testCompletion(String expression, String[] expectedCompletions) {
		int caretPosition = expression.length();
		List<String> completions;
		try {
			completions = extractCompletions(createParser().getCompletions(expression, caretPosition, testInstance));
		} catch (ParseException e) {
			throw new AssertionError("Exception during code completion: " + e.getMessage(), e);
		}
		assertTrue(completions.size() >= expectedCompletions.length, "expected completions: " + Arrays.asList(expectedCompletions) + ", actual completions: " + completions);
		for (int i = 0; i < expectedCompletions.length; i++) {
			assertEquals(expectedCompletions[i], completions.get(i), "expected completions: " + Arrays.asList(expectedCompletions) + ", actual completions: " + completions);
		}
	}

	void testInsertion(String expression, int caretPosition, String expectedResult) {
		List<CodeCompletion> sortedCompletions;
		try {
			sortedCompletions = getSortedCompletions(createParser().getCompletions(expression, caretPosition, testInstance));
		} catch (ParseException e) {
			throw new AssertionError("Exception during code completion: " + e.getMessage(), e);
		}
		assertFalse(sortedCompletions.isEmpty(), "No completions available");
		String expressionAfterInsertion = applyCompletion(expression, sortedCompletions.get(0));
		assertEquals(expectedResult, expressionAfterInsertion, "Unexpected expression after insertion");
	}

	void testCompletionWithError(String expression, int caretPosition, Class<? extends Exception> expectedExceptionClass) {
		try {
			createParser().getCompletions(expression, caretPosition, testInstance);
			fail("Expression: " + expression + " - Expected an exception");
		} catch (ParseException | IllegalStateException e) {
			assertEquals(expectedExceptionClass, e.getClass());
		}
	}
}
