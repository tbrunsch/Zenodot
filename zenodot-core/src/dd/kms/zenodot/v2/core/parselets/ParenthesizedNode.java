package dd.kms.zenodot.v2.core.parselets;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.List;

/**
 * An expression in parentheses
 */
public final class ParenthesizedNode extends AbstractNode
{
	private final Node	expression;

	public ParenthesizedNode(int start, int end, Node expression) {
		super(start, end);
		this.expression = expression;
	}

	public Node getExpression() {
		return expression;
	}

	@Override
	public List<Node> getChildren() {
		return children(expression);
	}
}
