package dd.kms.zenodot.tests.completionTests;

import dd.kms.zenodot.tests.completionTests.framework.CompletionTest;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTestBuilder;
import dd.kms.zenodot.tests.completionTests.framework.TestData;

import java.util.Collection;

public class ArrayConstructorTest extends CompletionTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass();
		return new CompletionTestBuilder()
			.testInstance(testInstance)
			.addTest("new int[", 		"i")
			.addTest("new int[]{ ",		"i")
			.addTest("new String[",		"i")
			.addTest("new String[]{ ",	"s")
			.build();
	}

	private static class TestClass
	{
		private final int i = 3;
		private final String s = "X";
	}
}
