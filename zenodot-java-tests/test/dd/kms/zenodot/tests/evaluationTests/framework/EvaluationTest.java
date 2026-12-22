package dd.kms.zenodot.tests.evaluationTests.framework;

import dd.kms.zenodot.tests.common.AbstractTest;
import dd.kms.zenodot.v2.java.api.CompiledExpression;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Subclasses provide the test cases with a static method {@code getTestData()}.
 */
public abstract class EvaluationTest extends AbstractTest<EvaluationTest>
{
	private boolean	testCompilation	= true;

	protected void skipCompilationTest() {
		this.testCompilation = false;
	}

	private TestExecutor prepare(TestData testData) {
		testInstance = testData.getTestInstance();
		TestConfigurator testConfigurator = testData.getConfigureSettingsFunction();
		if (testConfigurator != null) {
			testConfigurator.configure(this);
		}
		return testData.getTestExecutor();
	}

	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("getTestData")
	public void testEvaluation(TestData testData) {
		TestExecutor testExecutor = prepare(testData);
		try {
			testExecutor.executeTest(this, false);
		} finally {
			resetTestInstance();
		}
	}

	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("getTestData")
	public void testCompilation(TestData testData) {
		TestExecutor testExecutor = prepare(testData);
		Assumptions.assumeTrue(testCompilation, "The compilation test has been excluded for this class");
		try {
			testExecutor.executeTest(this, true);
		} finally {
			resetTestInstance();
		}
	}

	void testEvaluation(String expression, Object expectedValue, boolean compile) {
		ParserSettings settings = settingsBuilder.build();
		Object actualValue;
		try {
			ExpressionParser expressionParser = Parsers.createExpressionParserBuilder(settings)
				.variables(variables)
				.createExpressionParser();
			if (compile) {
				CompiledExpression compiledExpression = expressionParser.compile(expression, testInstance);
				actualValue = compiledExpression.evaluate(testInstance);
			} else {
				actualValue = expressionParser.evaluate(expression, testInstance);
			}
		} catch (ParseException e) {
			throw new AssertionError("Exception during expression evaluation: " + e.getMessage(), e);
		}
		assertEquals(expectedValue, actualValue, "Expression: " + expression);
	}

	void testEvaluationWithError(String expression, boolean compile, Class<? extends Exception> expectedExceptionClass) {
		ParserSettings settings = settingsBuilder.build();
		try {
			ExpressionParser expressionParser = Parsers.createExpressionParserBuilder(settings)
				.variables(variables)
				.createExpressionParser();
			Object unexpectedResult;
			if (compile) {
				CompiledExpression compiledExpression = expressionParser.compile(expression, testInstance);
				unexpectedResult = compiledExpression.evaluate(testInstance);
			} else {
				unexpectedResult = expressionParser.evaluate(expression, testInstance);
			}
			fail("Expression: " + expression + " - Expected an exception, but got " + unexpectedResult);
		} catch (ParseException e) {
			assertEquals(expectedExceptionClass, e.getClass(), "Expression: " + expression + " - " + e.getMessage());
		}
	}
}
