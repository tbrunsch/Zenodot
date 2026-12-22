package dd.kms.zenodot.tests.completionTests;

import dd.kms.zenodot.tests.completionTests.framework.CompletionTest;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTestBuilder;
import dd.kms.zenodot.tests.completionTests.framework.TestData;
import dd.kms.zenodot.v2.java.api.SemanticException;

import java.util.Collection;

public class NullTest extends CompletionTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass();
		CompletionTestBuilder testBuilder = new CompletionTestBuilder()
			.testInstance(testInstance)
			.configurator(test -> test.createVariable("myNull", null, false));

		testBuilder
			.addTest("f(",				"sNull", "toString()")
			.addTest("f((String) oN",	"oNull")
			.addTest("sNull.le",		"length()");

		testBuilder
			.addTestWithError("myNull.",	SemanticException.class)
			.addTestWithError("null.",		SemanticException.class);

		return testBuilder.build();
	}

	private static class TestClass
	{
		private String sNull = null;
		private Object oNull = null;
		private Integer iNull = null;
		private double[] daNull = null;

		int f(String s) { return 0; }
	}
}
