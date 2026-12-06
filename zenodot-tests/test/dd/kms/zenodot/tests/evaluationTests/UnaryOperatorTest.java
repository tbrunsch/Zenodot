package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.api.settings.EvaluationMode;
import dd.kms.zenodot.tests.common.ResettableTestClass;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTest;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTestBuilder;
import dd.kms.zenodot.tests.evaluationTests.framework.TestData;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

import java.util.Collection;

@RunWith(Parameterized.class)
public class UnaryOperatorTest extends EvaluationTest
{
	public UnaryOperatorTest(TestData testData) {
		super(testData);
	}

	@Parameters(name = "{0}")
	public static Collection<Object> getTestData() {
		TestClass testInstance = new TestClass();
		EvaluationTestBuilder testBuilder = new EvaluationTestBuilder().testInstance(testInstance);

		testBuilder
			.addTest("++b",					++testInstance.b)
			.addTest("get(++b).b",			testInstance.get(++testInstance.b).b)
			.addTest("++i",					++testInstance.i)
			.addTest("get(++i).i",			testInstance.get(++testInstance.i).i)
			.addTest("--b",					--testInstance.b)
			.addTest("get(--b).b",			testInstance.get(--testInstance.b).b)
			.addTest("--i",					--testInstance.i)
			.addTest("get(--i).i",			testInstance.get(--testInstance.i).i)
			.addTest("++f",					++testInstance.f)
			.addTest("--f",					--testInstance.f)
			.addTest("+b",					+testInstance.b)
			.addTest("+i",					+testInstance.i)
			.addTest("+f",					+testInstance.f)
			.addTest("-b",					-testInstance.b)
			.addTest("-i",					-testInstance.i)
			.addTest("-f",					-testInstance.f)
			.addTest("!false",				!false)
			.addTest("!true",				!true)
			.addTest("!(false || true)",	!(false || true))
			.addTest("!(true && false)",	!(true && false))
			.addTest("~12345", 				~12345);

		testBuilder
			.configurator(test -> test.evaluationMode(EvaluationMode.MIXED))
			.addTest("-\"1234567\".length()",		-"1234567".length());

		testBuilder
			.addTestWithError("++j")
			.addTestWithError("++s")
			.addTestWithError("--j")
			.addTestWithError("--s")
			.addTestWithError("+s")
			.addTestWithError("-s")
			.addTestWithError("!1")
			.addTestWithError("!null")
			.addTestWithError("~f");

		return testBuilder.build();
	}

	private static class TestClass implements ResettableTestClass
	{
		private byte b = 13;
		private int	i = -21;
		private float f = 2.5f;
		private final String s = "Test";
		private final int j = 123;

		@Override
		public void reset() {
			b = 13;
			i = -21;
			f = 2.5f;
		}

		TestClass get(int dummy) { return this; }
	}
}
