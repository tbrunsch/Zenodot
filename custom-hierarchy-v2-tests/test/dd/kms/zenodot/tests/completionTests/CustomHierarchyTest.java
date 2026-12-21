package dd.kms.zenodot.tests.completionTests;

import dd.kms.zenodot.v2.customhierarchy.CustomHierarchyExtension;
import dd.kms.zenodot.tests.common.CustomHierarchy;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTest;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTestBuilder;
import dd.kms.zenodot.tests.completionTests.framework.TestData;

import java.util.Collection;

public class CustomHierarchyTest extends CompletionTest
{
	public static Collection<Object> getTestData() {
		CustomHierarchyExtension customHierarchyExtension = CustomHierarchyExtension.create(CustomHierarchy.ROOT);

		return new CompletionTestBuilder()
			.configurator(test -> test.getSettingsBuilder().extension(customHierarchyExtension))
			.addTest("[Component Ma",											"Component Manager")
			.addTest("[Component Manager].comp",								"components")
			.addTest("[Excel Imp",												"Excel Importer")
			.addTest("[Excel Importer].comp",									"componentType")
			.addTest("[Excel Importer#A",										"Activity")
			.addTest("[Excel Importer#Activity].data",							"dataType")
			.addTest("[Productivity Calculation].data",							"dataItems")
			.addTest("[Productivity Calculation#Relative Prod",					"Relative Productivity", "Relative Productivity Potential")
			.addTest("[Productivity Calculation#Total Productivity (h)].val",	"value")
			.build();
	}
}
