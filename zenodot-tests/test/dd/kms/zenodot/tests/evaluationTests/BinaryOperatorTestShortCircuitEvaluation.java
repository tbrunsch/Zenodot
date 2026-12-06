package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.tests.common.ResettableTestClass;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTest;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTestBuilder;
import dd.kms.zenodot.tests.evaluationTests.framework.TestData;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import java.util.Collection;

import static org.junit.runners.Parameterized.Parameters;

@RunWith(Parameterized.class)
public class BinaryOperatorTestShortCircuitEvaluation extends EvaluationTest
{
	public BinaryOperatorTestShortCircuitEvaluation(TestData testData) {
		super(testData);
	}

	@Parameters(name = "{0}")
	public static Collection<Object> getTestData() {
		TestClass testInstance = new TestClass();
		EvaluationTestBuilder testBuilder = new EvaluationTestBuilder();

		testBuilder
			.testInstance(testInstance)
			.addTest("get(d = 7.0).d",			testInstance.get(testInstance.d = 7.0).d)
			.addTest("get(f = -1).f",			testInstance.get(testInstance.f = -1).f)
			.addTest("get(i = 13).i",			testInstance.get(testInstance.i = 13).i)
			.addTest("get(d = f = i = -3).d",	testInstance.get(testInstance.d = testInstance.f = testInstance.i = -3).d)
			.addTest("get(d = f = i = -3).f",	testInstance.get(testInstance.d = testInstance.f = testInstance.i = -3).f)
			.addTest("get(d = f = i = -3).i",	testInstance.get(testInstance.d = testInstance.f = testInstance.i = -3).i);

		testBuilder
			.addTestWithError("getCounter(FALSE() && 5")
			.addTestWithError("getCounter(TRUE() || 'X'")
			.addTestWithError("getCounter(FALSE() && false");

		return testBuilder.build();
	}

	private static class TestClass implements ResettableTestClass
	{
		private double 	d = 3.0;
		private float 	f = 2.f;
		private int		i = 5;

		@Override
		public void reset() {
			d = 3.0;
			f = 2.f;
			i = 5;
		}

		TestClass get(double dummy) {
			return this;
		}
	}
}
