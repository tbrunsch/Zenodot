package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTest;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTestBuilder;
import dd.kms.zenodot.tests.evaluationTests.framework.TestData;
import dd.kms.zenodot.v2.java.api.SemanticException;

import java.util.Arrays;
import java.util.Collection;

public class VarArgsTest extends EvaluationTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass();
		EvaluationTestBuilder testBuilder = new EvaluationTestBuilder().testInstance(testInstance);

		testBuilder
			.addTest("sum(d)",				3.5)
			.addTest("sum(d, i1)",			6.5)
			.addTest("sum(d, i1, i2)",		1.5)
			.addTest("sum(d, i1, i2, i3)",	12.5)
			.addTest("sum(d, i123)",		10.5)
			.addTest("sum(i1, i123)",		10.0);

		testBuilder
			.addTestWithError("sum()", SemanticException.class)
			.addTestWithError("sum(i1, d)", SemanticException.class)
			.addTestWithError("sum(d, i123, i1)", SemanticException.class)
			.addTestWithError("sum(d, i1, i123)", SemanticException.class)
			.addTestWithError("sum(d, i123, i123)", SemanticException.class);

		return testBuilder.build();
	}

	private static class TestClass
	{
		private double d = 3.5;
		private final int i1 = 3;
		private final int i2 = -5;
		private final int i3 = 11;
		private final int[] i123 = { 1, 2, 4 };

		double sum(double offset, int... ints) {
			return offset + Arrays.stream(ints).sum();
		}
	}
}
