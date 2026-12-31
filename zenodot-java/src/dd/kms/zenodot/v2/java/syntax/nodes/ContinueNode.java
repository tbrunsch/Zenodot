package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.Collections;
import java.util.List;

/**
 * {@code continue;} (labels are not supported)
 */
public final class ContinueNode extends AbstractNode implements StatementNode
{
	public ContinueNode(int start, int end) {
		super(start, end);
	}

	@Override
	public List<Node> getChildren() {
		return Collections.emptyList();
	}

	@Override
	public boolean canCompleteNormally() {
		return false;
	}
}
