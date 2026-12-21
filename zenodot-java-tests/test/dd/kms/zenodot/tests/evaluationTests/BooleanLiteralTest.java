package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTest;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTestBuilder;
import dd.kms.zenodot.tests.evaluationTests.framework.TestData;

import java.util.Collection;


public class BooleanLiteralTest extends EvaluationTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass();
		EvaluationTestBuilder testBuilder = new EvaluationTestBuilder().testInstance(testInstance);

		testBuilder
			.addTest("true",				true)
			.addTest("false",				false)
			.addTest("getBoolean(true)",	true)
			.addTest("getBoolean(false)",	false);

		testBuilder
			.addTestWithError("getBoolean(tru)")
			.addTestWithError("getBoolean(fals)")
			.addTestWithError("getBoolean(TRUE)")
			.addTestWithError("getBoolean(FALSE)");

		return testBuilder.build();
	}

	private static class TestClass
	{
		boolean getBoolean(boolean b) { return b; }
	}
}
