package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.Collections;
import java.util.List;

/**
 * {@code break;} (labels are not supported)
 */
public final class BreakNode extends AbstractNode implements StatementNode
{
	public BreakNode(int start, int end) {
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
