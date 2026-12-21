package dd.kms.zenodot.tests.completionTests;

import dd.kms.zenodot.tests.completionTests.framework.CompletionTest;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTestBuilder;
import dd.kms.zenodot.tests.completionTests.framework.TestData;

import java.util.Collection;

public class WildcardTest extends CompletionTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass();
		return new CompletionTestBuilder()
			.testInstance(testInstance)
			.configurator(test -> {
				test.importPackages("java.util");
				test.createVariable("tempFloatVariable", 13.5f, false);
				test.createVariable("tempCharVariable", 'c', false);
			})
			.addTest("xY", 								"xYZ", "xxYyZz", "xyz")
			.addTest("xYZ",								"xYZ", "xyz", "xxYyZz")
			.addUnstableTest("ArLi",					"ArrayList")
			.addUnstableTest("LHS",						"LinkedHashSet")
			.addTest("gVA",								"getValueAsDouble()", "getValueAsInt()")
			.addTest("geValA",							"getValueAsDouble()", "getValueAsInt()")
			.addTest("gVAD",							"getValueAsDouble()")
			.addTest("gVAI",							"getValueAsInt()")
			.addTest("tFV",								"tempFloatVariable")
			.addTest("tCV",								"tempCharVariable")
			.build();
	}

	private static class TestClass
	{
		private int xxyyzz;
		private int xyz;
		private int xYZ;
		private int xxYyZz;

		double getValueAsDouble() { return 0.0; }
		int getValueAsInt() { return 0; }
	}
}
