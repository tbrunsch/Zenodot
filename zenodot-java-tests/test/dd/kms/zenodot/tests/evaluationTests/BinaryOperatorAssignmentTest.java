package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.tests.common.ResettableTestClass;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTest;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTestBuilder;
import dd.kms.zenodot.tests.evaluationTests.framework.TestData;
import dd.kms.zenodot.v2.java.api.SemanticException;

import java.util.Collection;


public class BinaryOperatorAssignmentTest extends EvaluationTest
{
	public static Collection<Object> getTestData() {
		TestClass testInstance = new TestClass();
		EvaluationTestBuilder testBuilder = new EvaluationTestBuilder().testInstance(testInstance);

		testBuilder
			.addTest("getCounter(FALSE())",								testInstance.getCounter(testInstance.FALSE()))
			.addTest("getCounter(FALSE() && FALSE())",					testInstance.getCounter(testInstance.FALSE() && testInstance.FALSE()))
			.addTest("getCounter(FALSE() && TRUE())",					testInstance.getCounter(testInstance.FALSE() && testInstance.TRUE()))
			.addTest("getCounter(TRUE() && FALSE())",					testInstance.getCounter(testInstance.TRUE() && testInstance.FALSE()))
			.addTest("getCounter(TRUE() && TRUE())",					testInstance.getCounter(testInstance.TRUE() && testInstance.TRUE()))
			.addTest("getCounter(FALSE() || FALSE())",					testInstance.getCounter(testInstance.FALSE() || testInstance.FALSE()))
			.addTest("getCounter(FALSE() || TRUE())",					testInstance.getCounter(testInstance.FALSE() || testInstance.TRUE()))
			.addTest("getCounter(TRUE() || FALSE())",					testInstance.getCounter(testInstance.TRUE() || testInstance.FALSE()))
			.addTest("getCounter(TRUE() || TRUE())",					testInstance.getCounter(testInstance.TRUE() || testInstance.TRUE()))
			.addTest("npeTrigger != null && npeTrigger.counter > 0",	testInstance.npeTrigger != null && testInstance.npeTrigger.counter > 0);

		testBuilder
			.addTestWithError("reset().getCounter(FALSE() && 5", SemanticException.class)
			.addTestWithError("reset().getCounter(TRUE() || 'X'", SemanticException.class);

		return testBuilder.build();
	}

	private static class TestClass implements ResettableTestClass
	{
		private int counter 				= 0;
		private final TestClass npeTrigger	= null;

		@Override
		public void reset() {
			counter = 0;
		}

		boolean FALSE() {
			counter++;
			return false;
		}

		boolean TRUE() {
			counter++;
			return true;
		}

		int getCounter(boolean dummy) {
			return counter;
		}
	}
}
