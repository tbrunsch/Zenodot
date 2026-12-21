package dd.kms.zenodot.tests.completionTests;

import dd.kms.zenodot.v2.customhierarchy.CustomHierarchyExtension;
import dd.kms.zenodot.v2.customhierarchy.ObjectTreeNode;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTest;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTestBuilder;
import dd.kms.zenodot.tests.completionTests.framework.TestData;

import java.util.Arrays;
import java.util.Collection;

public class CustomHierarchyValidExpressionTest extends CompletionTest
{
	public static Collection<Object> getTestData() {
		/*
		 * Test that even valid expressions are not evaluated in completion mode.
		 * (Evaluations will result in an exception, so we only test that no
		 * exception is thrown.)
		 */
		return new CompletionTestBuilder()
			.configurator(CustomHierarchyValidExpressionTest::configureTest)
			.addTest("[node]")
			.build();
	}

	private static void configureTest(CompletionTest test) {
		ObjectTreeNode node = ObjectTreeNode.createLeafNode("node", 123);
		ObjectTreeNode root = new ObjectTreeNode() {
			@Override
			public String getName() {
				return null;
			}

			@Override
			public Iterable<ObjectTreeNode> getChildNodes() {
				return Arrays.asList(node);
			}

			@Override
			public Object getUserObject() {
				return null;
			}
		};
		CustomHierarchyExtension customHierarchyExtension = CustomHierarchyExtension.create(root);
		test.getSettingsBuilder().extension(customHierarchyExtension);
	}
}
