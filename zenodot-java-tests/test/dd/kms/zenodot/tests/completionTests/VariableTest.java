package dd.kms.zenodot.tests.completionTests;

import dd.kms.zenodot.tests.completionTests.framework.CompletionTest;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTestBuilder;
import dd.kms.zenodot.tests.completionTests.framework.TestData;

import java.util.Collection;

public class VariableTest extends CompletionTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass();
		return new CompletionTestBuilder()
			.testInstance(testInstance)
			.configurator(test -> {
				test.createVariable("xyz", 13.0, false);
				test.createVariable("abc", "Test", false);
			})
			.addTest("x",			"x", "xyz", "xy", "xyzw", "abc")
			.addTest("xy",			"xy", "xyz", "xyzw", "x", "abc")
			.addTest("xyz",			"xyz", "xyzw", "x", "xy", "abc")
			.addTest("xyzw",		"xyzw", "xyz", "x", "xy", "abc")
			.addTest("abc",			"abc", "xyz", "x", "xy", "xyzw")
			.addTest("test(",		"xyzw", "abc", "xyz", "x", "xy")
			.addTest("test(x",		"x", "xyzw", "xyz", "xy", "abc")
			.addTest("test(xy",		"xy", "xyzw", "xyz", "x", "abc")
			.addTest("test(xyz",	"xyz", "xyzw", "x", "xy", "abc")
			.addTest("test(xyzw",	"xyzw", "xyz", "x", "xy", "abc")
			.addTest("test(abc",	"abc", "xyzw", "xyz", "x", "xy")
			.build();
	}

	private static class TestClass
	{
		private int xy;
		private byte xyzw;
		private float x;

		void test(byte b) {}
	}
}
