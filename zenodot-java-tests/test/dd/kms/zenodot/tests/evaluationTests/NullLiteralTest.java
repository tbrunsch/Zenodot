package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTest;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTestBuilder;
import dd.kms.zenodot.tests.evaluationTests.framework.TestData;

import java.util.Collection;

public class NullLiteralTest extends EvaluationTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass();
		EvaluationTestBuilder testBuilder = new EvaluationTestBuilder().testInstance(testInstance);

		testBuilder
			.addTest("null",			null)
			.addTest("getObject(null)",	null);

		testBuilder
			.addTestWithError("nul")
			.addTestWithError("getObject(nul)")
			.addTestWithError("getObject(null");

		return testBuilder.build();
	}

	private static class TestClass
	{
		Object getObject(Object o) { return o; }
	}
}
