package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.List;

/**
 * {@code while (condition) body}
 */
public final class WhileNode extends AbstractNode
{
	private final Node	condition;
	private final Node	body;

	public WhileNode(int start, int end, Node condition, Node body) {
		super(start, end);
		this.condition = condition;
		this.body = body;
	}

	public Node getCondition() {
		return condition;
	}

	public Node getBody() {
		return body;
	}

	@Override
	public List<Node> getChildren() {
		return children(condition, body);
	}
}
