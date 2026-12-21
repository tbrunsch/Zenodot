package dd.kms.zenodot.v2.core.parselets;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.List;

/**
 * A statement that consists of an expression
 */
public final class ExpressionStatementNode extends AbstractNode
{
	private final Node	expression;

	public ExpressionStatementNode(int start, int end, Node expression) {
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
