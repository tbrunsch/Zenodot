package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTest;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTestBuilder;
import dd.kms.zenodot.tests.evaluationTests.framework.TestData;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.SyntaxException;

import java.util.Collection;

public class StringLiteralTest extends EvaluationTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass();
		EvaluationTestBuilder testBuilder = new EvaluationTestBuilder().testInstance(testInstance);

		testBuilder
			.addTest("\"xyz\"", "xyz")
			.addTest("getString(\"xyz\")",	"xyz")
			.addTest("getString(\"\\\"\")",	"\"")
			.addTest("getString(\"\\n\")",	"\n")
			.addTest("getString(\"\\r\")",	"\r")
			.addTest("getString(\"\\t\")",	"\t");

		testBuilder
			.addTestWithError("getString(xyz)", SemanticException.class)
			.addTestWithError("getString(\"xyz", SyntaxException.class)
			.addTestWithError("getString(\"xyz)", SyntaxException.class)
			.addTestWithError("getString(xyz\")", SemanticException.class)
			.addTestWithError("getString(\"\\\")", SyntaxException.class);

		return testBuilder.build();
	}

	private static class TestClass
	{
		String getString(String s) { return s; }
	}
}
