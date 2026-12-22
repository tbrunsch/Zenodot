package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTest;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTestBuilder;
import dd.kms.zenodot.tests.evaluationTests.framework.TestData;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.SemanticException;

import java.util.Collection;

public class NullTest extends EvaluationTest
{
	public static Collection<Object> getTestData() {
		TestClass testInstance = new TestClass();
		EvaluationTestBuilder testBuilder = new EvaluationTestBuilder()
			.testInstance(testInstance)
			.configurator(test -> test.createVariable("myNull", null, false));

		testBuilder
			.addTest("f(null)",				testInstance.f(null))
			.addTest("f(myNull)",			testInstance.f(null))
			.addTest("f(sNull)",			testInstance.f(testInstance.sNull))
			.addTest("f((String) oNull)",	testInstance.f((String) testInstance.oNull))
			.addTest("(String) null",		(String) null)
			.addTest("sNull + sNull",		testInstance.sNull + testInstance.sNull)
			.addTest("sNull + 0",			testInstance.sNull + 0)
			.addTest("0 + sNull",			0 + testInstance.sNull)
			.addTest("sNull + null",		testInstance.sNull + null)
			.addTest("null + sNull",		null + testInstance.sNull);

		testBuilder
			.addTestWithError("f(oNull)", SemanticException.class)
			.addTestWithError("null + 0", SemanticException.class)
			.addTestWithError("null + null", SemanticException.class)
			.addTestWithError("0 + null", SemanticException.class)
			.addTestWithError("0 + iNull", EvaluationException.class)
			.addTestWithError("!null", SemanticException.class)
			.addTestWithError("null.toString()", SemanticException.class)
			.addTestWithError("sNull.length()", EvaluationException.class)
			.addTestWithError("((TestClass) null).sNull", EvaluationException.class)
			.addTestWithError("daNull[0]", EvaluationException.class);

		return testBuilder.build();
	}

	private static class TestClass
	{
		private final String sNull = null;
		private final Object oNull = null;
		private final Integer iNull = null;
		private final double[] daNull = null;

		int f(String s) { return 0; }
	}
}
