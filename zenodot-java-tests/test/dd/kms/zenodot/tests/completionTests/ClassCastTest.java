package dd.kms.zenodot.tests.completionTests;

import dd.kms.zenodot.tests.completionTests.framework.CompletionTest;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTestBuilder;
import dd.kms.zenodot.tests.completionTests.framework.TestData;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.impl.utils.ClassUtils;

import java.util.Collection;


public class ClassCastTest extends CompletionTest
{
	public static Collection<Object> getTestData() {
		Object testInstance = new TestClass(5, -2.0);
		String packageName = ClassCastTest.class.getPackage().getName();
		String subpackageName = ClassUtils.getLeafOfPath(packageName);
		String className = ClassCastTest.class.getSimpleName();
		String testClassName = TestClass.class.getSimpleName();

		String qualifiedSubpackageNamePrefix = packageName.substring(0, packageName.length() - subpackageName.length() / 2);
		String qualifiedClassNamePrefix = packageName + "." + className.substring(0, className.length() / 2);

		return new CompletionTestBuilder()
			.testInstance(testInstance)
			.addTest("get((" + testClassName + ") o).",			"d", "i", "o")
			.addTest("get((" + testClassName + ") this).",		"d", "i", "o")
			.addTest("get(this).",								"d", "i", "o")	// no cast required for this
			.addTest("(" + qualifiedSubpackageNamePrefix,		subpackageName)
			.addTest("(" + qualifiedClassNamePrefix,			className)
			.addTestWithError("get(o).", 						SemanticException.class)
			.build();
	}

	private static class TestClass
	{
		private final int i;
		private final double d;
		private final Object o;

		TestClass(int i, double d) {
			this.i = i;
			this.d = d;
			o = this;
		}

		TestClass get(TestClass o) { return o; }
	}
}
