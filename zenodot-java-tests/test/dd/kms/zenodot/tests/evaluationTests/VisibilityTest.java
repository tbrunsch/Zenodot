package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.common.AccessModifier;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.tests.classesForTest.visibility.VisibilityTestUtils;
import dd.kms.zenodot.tests.classesForTest.visibility.VisibilityTestUtils.EntityType;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Collection;
import java.util.Collections;

public class VisibilityTest
{
	public static Collection<Object[]> getTestData() {
		return VisibilityTestUtils.getTestData();
	}

	private AccessModifier	outerClassModifier;
	private AccessModifier	innerModifier;
	private EntityType 		innerType;
	private AccessModifier	minimumAccessModifier;

	private void init(AccessModifier outerClassModifier, AccessModifier innerModifier, EntityType innerType, AccessModifier minimumAccessModifier) {
		this.outerClassModifier = outerClassModifier;
		this.innerModifier = innerModifier;
		this.innerType = innerType;
		this.minimumAccessModifier = minimumAccessModifier;
	}

	@ParameterizedTest
	@MethodSource("getTestData")
	public void testVisibilityQualifiedClasses(AccessModifier outerClassModifier, AccessModifier innerModifier, EntityType innerType, AccessModifier minimumAccessModifier) {
		init(outerClassModifier, innerModifier, innerType, minimumAccessModifier);
		testVisibility(true);
	}

	@ParameterizedTest
	@MethodSource("getTestData")
	public void testVisibilityUnqualifiedClasses(AccessModifier outerClassModifier, AccessModifier innerModifier, EntityType innerType, AccessModifier minimumAccessModifier) {
		init(outerClassModifier, innerModifier, innerType, minimumAccessModifier);
		testVisibility(false);
	}

	private void testVisibility(boolean useQualifiedClass) {
		ParserSettingsBuilder builder = ParserSettingsBuilder.create()
			.minimumFieldAccessModifier(minimumAccessModifier)
			.minimumMethodAccessModifier(minimumAccessModifier);
		if (!useQualifiedClass) {
			builder.importPackages(Collections.singletonList(VisibilityTestUtils.PACKAGE));
		}
		ParserSettings settings = builder.build();

		String outerEntityName = VisibilityTestUtils.getOuterEntityName(outerClassModifier);
		String innerEntityName = VisibilityTestUtils.getInnerEntityName(innerModifier, innerType);
		String unqualifiedEntityName = outerEntityName + "." + innerEntityName;
		String entityName = useQualifiedClass ? VisibilityTestUtils.PACKAGE + "." + unqualifiedEntityName : unqualifiedEntityName;
		String expression = innerType == EntityType.METHOD ? entityName + "()" : entityName;

		/*
		 * There seems to be no way to determine the access modifier of a class without
		 * loading it. Since we do not want to load all classes on the class path and
		 * there is not even an official way to determine whether a class has already
		 * been loaded, access modifiers of classes are not checked against the minimum
		 * access modifier.
		 */
		// boolean entityAccessible = outerClassModifier.compareTo(minimumAccessModifier) <= 0 && innerModifier.compareTo(minimumAccessModifier) <= 0;
		boolean entityAccessible = innerType == EntityType.CLASS || innerModifier.compareTo(minimumAccessModifier) <= 0;

		try {
			if (innerType == EntityType.CLASS) {
				Class<?> clazz = Parsers.createClassParser(settings).evaluate(expression);
				Assertions.assertTrue(entityAccessible, "Should not be able to access class '" + entityName + "'");
			} else {
				Object result = Parsers.createExpressionParser(settings).evaluate(expression, null);
				Assertions.assertTrue(entityAccessible, "Should not be able to access '" + expression + "'");
				Assertions.assertEquals(innerModifier.toString(), result, "Unexpected expression result of '" + expression + "'");
			}
		} catch (ParseException e) {
			Assertions.assertFalse(entityAccessible, "Could not access '" + expression + "'");
		}
	}
}
