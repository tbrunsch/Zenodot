package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTest;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTestBuilder;
import dd.kms.zenodot.tests.evaluationTests.framework.TestData;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;

import java.util.Collection;

public class MethodOverloadWithDynamicTypingTest extends EvaluationTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass();
		EvaluationTestBuilder testBuilder = new EvaluationTestBuilder().testInstance(testInstance);

		testBuilder
			.configurator(null)
			.addTestWithError("getTestClass(getTestClass(i)).myInt", SemanticException.class)
			.addTestWithError("getTestClass(getTestClass(j)).myString", SemanticException.class);

		testBuilder
			.configurator(test -> test.evaluationMode(EvaluationMode.DYNAMIC_TYPING))
			.addTest("getTestClass(getTestClass(i)).myInt",		7)
			.addTest("getTestClass(getTestClass(j)).myString",	"abc");

		testBuilder
			.configurator(test -> test.evaluationMode(EvaluationMode.DYNAMIC_TYPING))
			.addTestWithError("getTestClass(getTestClass(i)).myString", SemanticException.class)
			.addTestWithError("getTestClass(getTestClass(j)).myInt", SemanticException.class);

		return testBuilder.build();
	}

	private static class MemberClass1
	{
		private final int myInt = 7;
	}

	private static class MemberClass2
	{
		private final String myString = "abc";
	}

	private static class TestClass
	{
		private final int i = 0;
		private final int j = 1;

		Object getTestClass(int i) { return i == 0 ? new MemberClass1() : new MemberClass2(); }

		MemberClass1 getTestClass(MemberClass1 testClass) { return testClass; }
		MemberClass2 getTestClass(MemberClass2 testClass) { return testClass; }
	}
}
