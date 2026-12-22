package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTest;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTestBuilder;
import dd.kms.zenodot.tests.evaluationTests.framework.TestData;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.SyntaxException;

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
			.addTestWithError("getChar(x)", SemanticException.class)
			.addTestWithError("getChar('x", SyntaxException.class)
			.addTestWithError("getChar('x)", SyntaxException.class)
			.addTestWithError("getChar(x')", SemanticException.class)
			.addTestWithError("getChar('\')", SyntaxException.class);

		return testBuilder.build();
	}

	private static class TestClass
	{
		char getChar(char c) { return c; }
	}
}
