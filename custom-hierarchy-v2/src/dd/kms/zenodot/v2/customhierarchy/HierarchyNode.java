package dd.kms.zenodot.v2.customhierarchy;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A reference to a node of the custom hierarchy, e.g. {@code [Excel Importer#Activity]}
 */
public final class HierarchyNode extends AbstractNode
{
	private final List<HierarchyNameNode>	path;
	private final boolean					complete;

	public HierarchyNode(int start, int end, List<HierarchyNameNode> path, boolean complete) {
		super(start, end);
		this.path = Collections.unmodifiableList(new ArrayList<>(path));
		this.complete = complete;
	}

	/**
	 * The names of the nodes from the first level below the root to the referenced node
	 */
	public List<HierarchyNameNode> getPath() {
		return path;
	}

	/**
	 * {@code false} if the closing character is missing
	 */
	public boolean isComplete() {
		return complete;
	}

	@Override
	public List<Node> getChildren() {
		return Collections.unmodifiableList(path);
	}
}
