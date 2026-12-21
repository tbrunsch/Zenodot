package dd.kms.zenodot.tests.completionTests;

import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTest;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTestBuilder;
import dd.kms.zenodot.tests.completionTests.framework.TestData;

import java.util.Collection;

public class MethodArrayTest extends CompletionTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass();
		CompletionTestBuilder testBuilder = new CompletionTestBuilder().testInstance(testInstance);

		final String hashCode = "hashCode()";
		final String getClass = "getClass()";
		testBuilder
			.addTest("getTestClasses()[",			"xyz", hashCode, "xyzw", "xy")
			.addTest("getTestClasses()[x",			"xyz", "xyzw", "xy", hashCode)
			.addTest("getTestClasses()[xy",			"xy", "xyz", "xyzw", hashCode)
			.addTest("getTestClasses()[xyz",		"xyz", "xyzw", "xy", hashCode)
			.addTest("getTestClasses()[xyzw",		"xyzw", "xyz", "xy", hashCode)
			.addTest("getTestClasses()[get",		"getTestClasses()", getClass, "xyz", hashCode, "xyzw", "xy")
			.addTest("getTestClasses()[xyz].",		"xy", "xyz", "xyzw")
			.addTest("getTestClasses()[xyzw].x",	"xy", "xyz", "xyzw");

		testBuilder
			.addTestWithError("xy[",						ParseException.class)
			.addTestWithError("xyz[",						ParseException.class)
			.addTestWithError("xyzw[",						ParseException.class)
			.addTestWithError("getTestClasses()[xy].",		ParseException.class)
			.addTestWithError("getTestClasses()[xyz]", -1,	IllegalStateException.class)
			.addTestWithError("getTestClasses()[xyz)",		ParseException.class);

		return testBuilder.build();
	}

	private static class TestClass
	{
		private String 		xy		= "xy";
		private int 		xyz		= 7;
		private char		xyzw	= 'W';

		private TestClass[] getTestClasses() { return new TestClass[0]; }
	}
}
