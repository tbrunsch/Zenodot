package dd.kms.zenodot.tests.completionTests;

import dd.kms.zenodot.tests.completionTests.framework.CompletionTest;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTestBuilder;
import dd.kms.zenodot.tests.completionTests.framework.TestData;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;

import java.util.Collection;
import java.util.stream.IntStream;

public class MethodArrayWithDynamicTypingTest extends CompletionTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass();
		CompletionTestBuilder testBuilder = new CompletionTestBuilder().testInstance(testInstance);

		testBuilder
			.configurator(null)
			.addTestWithError("getArray(size)[", SemanticException.class);

		testBuilder
			.configurator(test -> test.evaluationMode(EvaluationMode.DYNAMIC_TYPING))
			.addTest("getArray(size)[",			"index", "size")
			.addTest("getArray(size)[index].",	"index", "size");

		return testBuilder.build();
	}

	private static class TestClass
	{
		private int index	= 1;
		private int size 	= 3;

		private Object getArray(int size) {
			return IntStream.range(0, size).mapToObj(i -> new TestClass()).toArray(n -> new TestClass[n]);
		}
	}
}
