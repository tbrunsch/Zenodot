package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.List;

/**
 * {@code do body while (condition);}
 */
public final class DoWhileNode extends AbstractNode
{
	private final Node	body;
	private final Node	condition;

	public DoWhileNode(int start, int end, Node body, Node condition) {
		super(start, end);
		this.body = body;
		this.condition = condition;
	}

	public Node getBody() {
		return body;
	}

	public Node getCondition() {
		return condition;
	}

	@Override
	public List<Node> getChildren() {
		return children(body, condition);
	}
}
