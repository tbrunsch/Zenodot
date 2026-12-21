package dd.kms.zenodot.tests.completionTests;

import dd.kms.zenodot.v2.customhierarchy.CustomHierarchyExtension;
import dd.kms.zenodot.tests.common.CustomHierarchy;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTest;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTestBuilder;
import dd.kms.zenodot.tests.completionTests.framework.TestData;

import java.util.Collection;

public class CustomHierarchyWildcardTest extends CompletionTest
{
	public static Collection<Object> getTestData() {
		CustomHierarchyExtension customHierarchyExtension = CustomHierarchyExtension.create(CustomHierarchy.ROOT);

		return new CompletionTestBuilder()
			.configurator(test -> test.getSettingsBuilder().extension(customHierarchyExtension))
			.addTest("[CM",								"Component Manager")
			.addTest("[Productivity Calculation#RP",	"Relative Productivity", "Relative Productivity Potential")
			.build();
	}
}
