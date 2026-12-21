package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.Collections;
import java.util.List;

/**
 * The keyword {@code this}
 */
public final class ThisNode extends AbstractNode
{
	public ThisNode(int start, int end) {
		super(start, end);
	}

	@Override
	public List<Node> getChildren() {
		return Collections.emptyList();
	}
}
