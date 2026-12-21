package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTest;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTestBuilder;
import dd.kms.zenodot.tests.evaluationTests.framework.TestData;

import java.util.Collection;

public class CharacterLiteralTest extends EvaluationTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass();
		EvaluationTestBuilder testBuilder = new EvaluationTestBuilder().testInstance(testInstance);

		testBuilder
			.addTest("'x'", 			'x')
			.addTest("getChar('x')",	'x')
			.addTest("getChar('\\'')",	'\'')
			.addTest("getChar('\"')",	'"')
			.addTest("getChar('\\\"')",	'\"')
			.addTest("getChar('\\n')",	'\n')
			.addTest("getChar('\\r')",	'\r')
			.addTest("getChar('\\t')",	'\t');

		testBuilder
			.addTestWithError("getChar(x)")
			.addTestWithError("getChar('x")
			.addTestWithError("getChar('x)")
			.addTestWithError("getChar(x')")
			.addTestWithError("getChar('\')");

		return testBuilder.build();
	}

	private static class TestClass
	{
		char getChar(char c) { return c; }
	}
}
