package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.List;

/**
 * {@code throw expression;}
 */
public final class ThrowNode extends AbstractNode
{
	private final Node	expression;

	public ThrowNode(int start, int end, Node expression) {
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
