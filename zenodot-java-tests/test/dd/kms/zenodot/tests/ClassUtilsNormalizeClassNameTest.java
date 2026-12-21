package dd.kms.zenodot.tests;

import dd.kms.zenodot.v2.java.impl.utils.ClassUtils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class ClassUtilsNormalizeClassNameTest
{
	@Test
	public void testUnexpectedSyntax() {
		Assertions.assertThrows(ClassNotFoundException.class, () -> ClassUtils.normalizeClassName("dd.kms.zenodot.tests.classesForTest.visibility$PublicOuterClass.PublicInnerClass"));
	}

	@Test
	public void testNonExistingTopLevelClass() {
		Assertions.assertThrows(ClassNotFoundException.class, () -> ClassUtils.normalizeClassName("dd.kms.zenodot.tests.classesForTest.visibility.Whatever"));
	}

	@Test
	public void testNormalizedClassNameNonExistingTopLevelClass() {
		Assertions.assertThrows(ClassNotFoundException.class, () -> ClassUtils.normalizeClassName("dd.kms.zenodot.tests.classesForTest.visibility.Whatever$InnerClass"));
	}

	@Test
	public void testRegularClassNameNonExistingTopLevelClass() {
		Assertions.assertThrows(ClassNotFoundException.class, () -> ClassUtils.normalizeClassName("dd.kms.zenodot.tests.classesForTest.visibility.Whatever.InnerClass"));
	}

	@Test
	public void testTopLevelClassName() throws ClassNotFoundException {
		String topLevelClassName = "dd.kms.zenodot.tests.classesForTest.visibility.PublicOuterClass";
		String actual = ClassUtils.normalizeClassName(topLevelClassName);
		Assertions.assertEquals(topLevelClassName, actual);
	}

	@Test
	public void testNormalizedInnerClassName() throws ClassNotFoundException {
		String normalizedClassName = "dd.kms.zenodot.tests.classesForTest.visibility.PublicOuterClass$PublicInnerClass";
		String actual = ClassUtils.normalizeClassName(normalizedClassName);
		Assertions.assertEquals(normalizedClassName, actual);
	}

	@Test
	public void testRegularInnerClassName() throws ClassNotFoundException {
		String regularClassName = "dd.kms.zenodot.tests.classesForTest.visibility.PublicOuterClass.PublicInnerClass";
		String actual = ClassUtils.normalizeClassName(regularClassName);
		String normalizedClassName = regularClassName.replace(".PublicInnerClass", "$PublicInnerClass");
		Assertions.assertEquals(normalizedClassName, actual);

	}
}
