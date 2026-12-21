package dd.kms.zenodot.tests.completionTests;

import dd.kms.zenodot.tests.completionTests.framework.CompletionTest;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTestBuilder;
import dd.kms.zenodot.tests.completionTests.framework.TestData;

import java.util.Collection;


public class ClassObjectTest extends CompletionTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass();

		return new CompletionTestBuilder().testInstance(testInstance)
			.addTest("test(TestClass.CL",							"CLOSED")
			.addTest("test(TestClass.cla",							"class")
			.addTest("test(TestClass.class.getSimpleName()).clos",	"closed")
			.addInsertionTest("test(TestCla^.class.getSimpleName()).cl", '^', "test(TestClass.class.getSimpleName()).cl")
			.build();
	}

	private static class TestClass
	{
		private static String 	CLOSED = "closed";

		private String			closed	= "closed";

		TestClass test(String s) { return null;}
	}
}
