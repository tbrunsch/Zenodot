package dd.kms.zenodot.v2.core.operators;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.List;

/**
 * A binary operation {@code left operator right}
 */
public final class BinaryOperationNode extends AbstractNode
{
	private final String	operator;
	private final Node		left;
	private final Node		right;

	public BinaryOperationNode(int start, int end, String operator, Node left, Node right) {
		super(start, end);
		this.operator = operator;
		this.left = left;
		this.right = right;
	}

	public String getOperator() {
		return operator;
	}

	public Node getLeft() {
		return left;
	}

	public Node getRight() {
		return right;
	}

	@Override
	public List<Node> getChildren() {
		return children(left, right);
	}

	@Override
	public String toString() {
		return "BinaryOperation '" + operator + "'";
	}
}
