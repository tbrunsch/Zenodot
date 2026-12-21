package dd.kms.zenodot.v2.customhierarchy;

import dd.kms.zenodot.v2.customhierarchy.impl.LeafObjectTreeNode;

/**
 * A node of the custom hierarchy that is made accessible by the {@link CustomHierarchyExtension}
 */
public interface ObjectTreeNode
{
	static ObjectTreeNode createLeafNode(String name, Object userObject) {
		return new LeafObjectTreeNode(name, userObject);
	}

	String getName();
	Iterable<? extends ObjectTreeNode> getChildNodes();

	/**
	 * The value of an expression that refers to this node
	 */
	Object getUserObject();
}
