package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.Collections;
import java.util.List;

/**
 * {@code ;}
 */
public final class EmptyStatementNode extends AbstractNode
{
	public EmptyStatementNode(int start, int end) {
		super(start, end);
	}

	@Override
	public List<Node> getChildren() {
		return Collections.emptyList();
	}
}
