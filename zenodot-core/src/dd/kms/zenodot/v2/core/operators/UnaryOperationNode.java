package dd.kms.zenodot.v2.core.operators;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.List;

/**
 * A unary operation, either prefix ({@code -x}, {@code ++x}) or postfix ({@code x++})
 */
public final class UnaryOperationNode extends AbstractNode
{
	private final String	operator;
	private final Node		operand;
	private final boolean	postfix;

	public UnaryOperationNode(int start, int end, String operator, Node operand, boolean postfix) {
		super(start, end);
		this.operator = operator;
		this.operand = operand;
		this.postfix = postfix;
	}

	public String getOperator() {
		return operator;
	}

	public Node getOperand() {
		return operand;
	}

	public boolean isPostfix() {
		return postfix;
	}

	@Override
	public List<Node> getChildren() {
		return children(operand);
	}

	@Override
	public String toString() {
		return "UnaryOperation '" + operator + "'" + (postfix ? " (postfix)" : "");
	}
}
