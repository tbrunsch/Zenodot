package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTest;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTestBuilder;
import dd.kms.zenodot.tests.evaluationTests.framework.TestData;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;

import java.util.Collection;

public class MethodArgumentsTest extends EvaluationTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass();
		EvaluationTestBuilder testBuilder = new EvaluationTestBuilder().testInstance(testInstance);

		testBuilder
			.configurator(null)
			.addTest("doubleAdd(i,d)", 5.5);

		testBuilder
			.configurator(null)
			.addTestWithError("doubleAdd(d,i)", SemanticException.class);

		testBuilder
			.configurator(null)
			.addTestWithError("objectAdd(i,objectAdd(i,d))", SemanticException.class);

		testBuilder
			.configurator(test -> test.evaluationMode(EvaluationMode.DYNAMIC_TYPING))
			.addTest("objectAdd(i,objectAdd(i,d))", 8.5);

		return testBuilder.build();
	}

	private static class TestClass
	{
		private final int i = 3;
		private final double d = 2.5;

		double doubleAdd(int a, double b) { return a + b; }
		Object objectAdd(int a, double b) { return a + b; }
	}
}
