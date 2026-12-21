package dd.kms.zenodot.v2.customhierarchy;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.Collections;
import java.util.List;

/**
 * The name of one node in a {@link HierarchyNode}. It may contain any character except for the separator
 * and the closing character.
 */
public final class HierarchyNameNode extends AbstractNode
{
	private final String	name;

	public HierarchyNameNode(int start, int end, String name) {
		super(start, end);
		this.name = name;
	}

	public String getName() {
		return name;
	}

	@Override
	public List<Node> getChildren() {
		return Collections.emptyList();
	}
}
