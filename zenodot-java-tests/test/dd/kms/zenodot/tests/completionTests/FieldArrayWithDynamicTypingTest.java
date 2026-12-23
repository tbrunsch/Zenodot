package dd.kms.zenodot.tests.completionTests;

import dd.kms.zenodot.tests.completionTests.framework.CompletionTest;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTestBuilder;
import dd.kms.zenodot.tests.completionTests.framework.TestData;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;

import java.util.Collection;

public class FieldArrayWithDynamicTypingTest extends CompletionTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass();
		CompletionTestBuilder testBuilder = new CompletionTestBuilder().testInstance(testInstance);

		testBuilder
			.configurator(null)
			.addTestWithError("array[", SemanticException.class);

		testBuilder
			.configurator(test -> test.evaluationMode(EvaluationMode.MIXED))
			.addTest("array[",		"i0", "i1", "i2")
			.addTest("array[i0].",	"value")
			.addTest("array[i1].",	"index")
			.addInsertionTest("arr^[i1].", '^', "array[i1].");

		testBuilder
			.configurator(test -> test.evaluationMode(EvaluationMode.MIXED))
			.addTestWithError("array[i2].",					EvaluationException.class)
			.addTestWithError("array[array[i1].index].",	EvaluationException.class);

		return testBuilder.build();
	}

	private static class ElementClass0
	{
		private double value = 1.0;
	}

	private static class ElementClass1
	{
		private int index = 3;
	}

	private static class TestClass
	{
		private int 	i0		= 0;
		private int		i1		= 1;
		private int 	i2		= 2;

		private Object 	array	= new Object[] { new ElementClass0(), new ElementClass1() };
	}
}
