package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTest;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTestBuilder;
import dd.kms.zenodot.tests.evaluationTests.framework.TestData;

import java.util.Collection;

public class MethodTest extends EvaluationTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass();
		return new EvaluationTestBuilder()
			.testInstance(testInstance)
			.addTest("getInt()",	3)
			.addTest("getDouble()",	2.7)
			.addTest("getString()",	"xyz")
			.build();
	}

	private static class TestClass
	{
		int getInt() { return 3; }
		double getDouble() { return 2.7; }
		String getString() { return "xyz"; }
	}
}
