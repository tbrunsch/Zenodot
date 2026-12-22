package dd.kms.zenodot.tests.completionTests;

import dd.kms.zenodot.tests.completionTests.framework.CompletionTest;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTestBuilder;
import dd.kms.zenodot.tests.completionTests.framework.TestData;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.common.AccessModifier;

import java.util.Collection;

public class ExceptionTest extends CompletionTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass();
		CompletionTestBuilder testBuilder = new CompletionTestBuilder().testInstance(testInstance);

		testBuilder
			.configurator(null)
			.addTest("doSomething(getInt(s), ",	"x");

		testBuilder
			.configurator(null)
			.addTestWithError("String.valueOf(x = 2.0).l", SemanticException.class);

		testBuilder
			.configurator(test -> test.minimumFieldAccessModifier(AccessModifier.PACKAGE_PRIVATE))
			.addTestWithError("x = 2.0", SemanticException.class);

		testBuilder
			.configurator(test -> test.evaluationMode(EvaluationMode.DYNAMIC_TYPING))
			.addTestWithError("doSomething(getInt(s), ",	EvaluationException.class)
			.addTestWithError("doSomething(++i)",			SemanticException.class)
			.addTestWithError("new TestClass('c').",		EvaluationException.class);

		return testBuilder.build();
	}

	private static class TestClass
	{
		private final String	s = "";
		private final double	x = 1.0;
		private final int		i = 13;

		TestClass() {}

		TestClass(char c) {
			throw new UnsupportedOperationException();
		}

		int getInt(String s) {
			throw new UnsupportedOperationException();
		}

		void doSomething(byte b, String s) {}
		void doSomething(int i, double d) {}
	}
}
