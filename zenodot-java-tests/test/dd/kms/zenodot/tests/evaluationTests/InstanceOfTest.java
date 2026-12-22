package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTest;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTestBuilder;
import dd.kms.zenodot.tests.evaluationTests.framework.TestData;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.SyntaxException;

import java.util.Collection;

public class InstanceOfTest extends EvaluationTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass();
		EvaluationTestBuilder testBuilder = new EvaluationTestBuilder().testInstance(testInstance);

		testBuilder
			.addTest("\"String\" instanceof String", "String" instanceof String)
			.addTest("\"String\" instanceof Object", "String" instanceof Object)
			.addTest("\"String\" instanceof Double", false)
			.addTest("null instanceof Object", null instanceof Object)
			.addTest("s instanceof Object", true)
			.addTest("s instanceof String", true)
			.addTest("l instanceof Object", true)
			.addTest("l instanceof String", false)
			.addTest("o instanceof Object", false)
			.addTest("o instanceof String", false)
			.addTest("test() instanceof String", true)
			.addTest("test() instanceof Double", false);

		testBuilder
			.addTest("(1 == 2) == l instanceof String", true)
			.addTest("(i == 3) == s instanceof String", true)
			.addTest("(Boolean) (s instanceof Object) instanceof Boolean", true)
			.addTest("(Boolean) (s instanceof Object) instanceof String", false);

		testBuilder
			.addTestWithError("1 instanceof Object", SemanticException.class)
			.addTestWithError("1 instanceof 2", SyntaxException.class)
			.addTestWithError("i instanceof Object", SemanticException.class)
			.addTestWithError("d instanceof Object", SemanticException.class)
			.addTestWithError("d + i instanceof Object", SemanticException.class)
			.addTestWithError("(1 == 2) < l instanceof String", SemanticException.class)
			.addTestWithError("s instanceof Object instanceof Boolean", SemanticException.class)
			.addTestWithError("(s instanceof Object) instanceof Boolean", SemanticException.class);

		return testBuilder.build();
	}

	private static class TestClass
	{
		private final int i = 3;
		private final double d = 2.4;
		private final String s = "xyz";
		private final Object l = 1L;
		private final Object o = null;

		private Object test() { return "s"; }
	}
}
