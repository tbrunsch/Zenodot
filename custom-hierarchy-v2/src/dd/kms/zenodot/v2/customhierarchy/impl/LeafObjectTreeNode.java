package dd.kms.zenodot.v2.customhierarchy.impl;

import dd.kms.zenodot.v2.customhierarchy.ObjectTreeNode;

import java.util.Collections;

public final class LeafObjectTreeNode implements ObjectTreeNode
{
	private final String	name;
	private final Object	userObject;

	public LeafObjectTreeNode(String name, Object userObject) {
		this.name = name;
		this.userObject = userObject;
	}

	@Override
	public String getName() {
		return name;
	}

	@Override
	public Iterable<ObjectTreeNode> getChildNodes() {
		return Collections.emptyList();
	}

	@Override
	public Object getUserObject() {
		return userObject;
	}
}
