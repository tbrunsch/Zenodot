package dd.kms.zenodot.tests.evaluationTests;

import dd.kms.zenodot.v2.customhierarchy.CustomHierarchyExtension;
import dd.kms.zenodot.tests.common.CustomHierarchy;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTest;
import dd.kms.zenodot.tests.evaluationTests.framework.EvaluationTestBuilder;
import dd.kms.zenodot.tests.evaluationTests.framework.TestData;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.SyntaxException;

import java.util.Collection;

public class CustomHierarchyCustomCharacterTest extends EvaluationTest
{
	public static Collection<Object> getTestData() {
		CustomHierarchyExtension customHierarchyExtension = CustomHierarchyExtension.create(CustomHierarchy.ROOT).hierarchyCharacters('<', '|', '>');

		EvaluationTestBuilder testBuilder = new EvaluationTestBuilder().configurator(test -> test.getSettingsBuilder().extension(customHierarchyExtension));

		testBuilder
			.addTest("<Component Manager>",											CustomHierarchy.COMPONENT_MANAGER)
			.addTest("<Component Manager>.components.get(0)",						CustomHierarchy.COMPONENT_MANAGER.getComponents().get(0))
			.addTest("<Excel Importer>",											CustomHierarchy.EXCEL_IMPORTER)
			.addTest("<Excel Importer>.componentType",								CustomHierarchy.EXCEL_IMPORTER.getComponentType())
			.addTest("<Excel Importer|Activity>",									CustomHierarchy.ACTIVITY)
			.addTest("<Excel Importer|Activity>.dataType",							CustomHierarchy.ACTIVITY.getDataType())
			.addTest("<Productivity Calculation>.dataItems.get(1)",					CustomHierarchy.PRODUCTIVITY_CALCULATION.getDataItems().get(1))
			.addTest("<Productivity Calculation|Relative Productivity Potential>",	CustomHierarchy.RELATIVE_PRODUCTIVITY_POTENTIAL)
			.addTest("<Productivity Calculation|Total Productivity (h)>.value",		CustomHierarchy.TOTAL_PRODUCTIVITY.getValue());

		testBuilder
			.addTestWithError("Component Manager", SemanticException.class)
			.addTestWithError("<Component Manager", SyntaxException.class)
			.addTestWithError("<Component Management>", SemanticException.class)
			.addTestWithError("<Excel Importer|componentType>", SemanticException.class);

		return testBuilder.build();
	}
}
