package dd.kms.zenodot.tests.completionTests;

import dd.kms.zenodot.tests.completionTests.framework.CompletionTest;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTestBuilder;
import dd.kms.zenodot.tests.completionTests.framework.TestData;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;

import java.util.Collection;

public class MethodArgumentsWithDynamicTypingTest extends CompletionTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass();
		CompletionTestBuilder testBuilder = new CompletionTestBuilder().testInstance(testInstance);

		testBuilder
			.configurator(null)
			.addTestWithError("getTestClassObject(getObject()).get", SemanticException.class);

		testBuilder
			.configurator(test -> test.evaluationMode(EvaluationMode.DYNAMIC_TYPING))
			.addTest("getTestClassObject(getObject()).get", "getObject()", "getTestClassObject()", "getClass()");

		return testBuilder.build();
	}

	private static class TestClass
	{
		private Object getObject() { return new TestClass(); }
		private Object getTestClassObject(TestClass testClass) { return testClass.getObject(); }
	}
}
