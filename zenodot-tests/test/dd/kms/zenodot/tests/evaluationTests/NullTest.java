package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTest;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTestBuilder;
import dd.kms.zenodot.tests.evaluationTests.framework.TestData;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

import java.util.Collection;

@RunWith(Parameterized.class)
public class NullTest extends EvaluationTest
{
	public NullTest(TestData testData) {
		super(testData);
	}

	@Parameters(name = "{0}")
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
			.addTestWithError("f(oNull)")
			.addTestWithError("null + 0")
			.addTestWithError("null + null")
			.addTestWithError("0 + null")
			.addTestWithError("0 + iNull")
			.addTestWithError("!null")
			.addTestWithError("null.toString()")
			.addTestWithError("sNull.length()")
			.addTestWithError("((TestClass) null).sNull")
			.addTestWithError("daNull[0]");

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
