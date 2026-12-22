package dd.kms.zenodot.tests.completionTests;

import dd.kms.zenodot.tests.completionTests.framework.CompletionTest;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTestBuilder;
import dd.kms.zenodot.tests.completionTests.framework.TestData;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;

import java.util.Collection;

public class MethodOverloadWithDynamicTypingTest extends CompletionTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClassC();
		CompletionTestBuilder testBuilder = new CompletionTestBuilder().testInstance(testInstance);

		testBuilder
			.configurator(null)
			.addTestWithError("getTestClass(getTestClass(i)).", SemanticException.class);

		testBuilder
			.configurator(test -> test.evaluationMode(EvaluationMode.DYNAMIC_TYPING))
			.addTest("getTestClass(getTestClass(i)).", "myInt")
			.addTest("getTestClass(getTestClass(j)).", "myString");

		return testBuilder.build();
	}

	private static class TestClassA
	{
		private int myInt;
	}

	private static class TestClassB
	{
		private String myString;
	}

	private static class TestClassC
	{
		private int i = 0;
		private int j = 1;

		Object getTestClass(int i) { return i == 0 ? new TestClassA() : new TestClassB(); }

		TestClassA getTestClass(TestClassA testClass) { return testClass; }
		TestClassB getTestClass(TestClassB testClass) { return testClass; }
	}
}
