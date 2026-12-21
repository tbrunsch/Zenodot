package dd.kms.zenodot.tests.completionTests;

import com.google.common.collect.Iterables;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.common.AccessModifier;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.result.CodeCompletionType;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.tests.classesForTest.visibility.VisibilityTestUtils;
import dd.kms.zenodot.tests.classesForTest.visibility.VisibilityTestUtils.EntityType;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTest;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

public class VisibilityTest
{
	public static Collection<Object[]> getTestData() {
		return VisibilityTestUtils.getTestData();
	}

	private AccessModifier	outerClassModifier;
	private AccessModifier	innerModifier;
	private EntityType		innerType;
	private AccessModifier	minimumAccessModifier;

	private void init(AccessModifier outerClassModifier, AccessModifier innerModifier, EntityType innerType, AccessModifier minimumAccessModifier) {
		this.outerClassModifier = outerClassModifier;
		this.innerModifier = innerModifier;
		this.innerType = innerType;
		this.minimumAccessModifier = minimumAccessModifier;
	}

	@ParameterizedTest
	@MethodSource("getTestData")
	public void testVisibilityQualifiedClasses(AccessModifier outerClassModifier, AccessModifier innerModifier, EntityType innerType, AccessModifier minimumAccessModifier) throws ParseException {
		init(outerClassModifier, innerModifier, innerType, minimumAccessModifier);
		testVisibility(true);
	}

	@ParameterizedTest
	@MethodSource("getTestData")
	public void testVisibilityUnqualifiedClasses(AccessModifier outerClassModifier, AccessModifier innerModifier, EntityType innerType, AccessModifier minimumAccessModifier) throws ParseException {
		init(outerClassModifier, innerModifier, innerType, minimumAccessModifier);
		testVisibility(false);
	}

	private void testVisibility(boolean useQualifiedClass) throws ParseException {
		ParserSettingsBuilder builder = ParserSettingsBuilder.create()
			.minimumFieldAccessModifier(minimumAccessModifier)
			.minimumMethodAccessModifier(minimumAccessModifier);
		if (!useQualifiedClass) {
			builder.importPackages(Collections.singletonList(VisibilityTestUtils.PACKAGE));
		}
		ParserSettings settings = builder.build();

		String outerEntityName = VisibilityTestUtils.getOuterEntityName(outerClassModifier);
		String qualifiedOuterEntityName = VisibilityTestUtils.getQualifiedOuterEntityName(outerClassModifier);
		String innerEntityName = VisibilityTestUtils.getInnerEntityName(innerModifier, innerType);
		String unqualifiedEntityName = outerEntityName + "." + innerEntityName;
		String unqualifiedExpression = unqualifiedEntityName.substring(0, unqualifiedEntityName.length() - innerType.getInnerEntityName().length() / 2);

		String expression = useQualifiedClass ? VisibilityTestUtils.PACKAGE + "." + unqualifiedExpression : unqualifiedExpression;
		String completionString =
			innerType == EntityType.METHOD	? innerEntityName + "()" :
			innerType == EntityType.CLASS	? innerEntityName + " (" + qualifiedOuterEntityName + ")"
											: innerEntityName;

		/*
		 * There seems to be no way to determine the access modifier of a class without
		 * loading it. Since we do not want to load all classes on the class path and
		 * there is not even an official way to determine whether a class has already
		 * been loaded, access modifiers of classes are not checked against the minimum
		 * access modifier.
		 */
		// boolean suggestEntity = outerClassModifier.compareTo(minimumAccessModifier) <= 0 && innerModifier.compareTo(minimumAccessModifier) <= 0;
		boolean suggestEntity = innerType == EntityType.CLASS || innerModifier.compareTo(minimumAccessModifier) <= 0;

		List<CodeCompletion> completions = Parsers.createExpressionParser(settings).getCompletions(expression, expression.length(), null);
		if (suggestEntity) {
			List<CodeCompletion> sortedCompletions = CompletionTest.getSortedCompletions(completions);
			CodeCompletion firstCompletion = Iterables.getFirst(sortedCompletions, null);
			Assertions.assertFalse(firstCompletion == null, "Found no completions");
			Assertions.assertEquals(completionString, firstCompletion.toString(), "Unexpected first completion");
			Assertions.assertEquals(getExpectedCompletionType(), firstCompletion.getType(), "Unexpected code completion type");
		} else {
			boolean suggestedEntity = completions.stream().anyMatch(completion -> completion.toString().equals(completionString));
			Assertions.assertFalse(suggestedEntity, "The completion '" + completionString + "' has been suggested although it is not visible");
		}
	}

	private CodeCompletionType getExpectedCompletionType() {
		switch (innerType) {
			case FIELD:
				return CodeCompletionType.FIELD;
			case METHOD:
				return CodeCompletionType.METHOD;
			case CLASS:
				return CodeCompletionType.CLASS;
			default:
				throw new IllegalArgumentException("Unsupported type: " + innerType);
		}
	}
}
