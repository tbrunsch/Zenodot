package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTest;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTestBuilder;
import dd.kms.zenodot.tests.evaluationTests.framework.TestData;

import java.util.Collection;


public class ClassObjectTest extends EvaluationTest
{
	public static Collection<Object> getTestData() {
		return new EvaluationTestBuilder()
			.addTest("Object.class",					Object.class)
			.addTest("Object.class.getSimpleName()",	Object.class.getSimpleName())
			.addTest("String.class",					String.class)
			.addTest("String.class.getSimpleName()",	String.class.getSimpleName())
			.build();
	}
}
