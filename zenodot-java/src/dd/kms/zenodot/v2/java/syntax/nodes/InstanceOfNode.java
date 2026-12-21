package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.List;

/**
 * {@code operand instanceof Type}
 */
public final class InstanceOfNode extends AbstractNode
{
	private final Node	operand;
	private final TypeNode	type;

	public InstanceOfNode(int start, int end, Node operand, TypeNode type) {
		super(start, end);
		this.operand = operand;
		this.type = type;
	}

	public Node getOperand() {
		return operand;
	}

	public TypeNode getType() {
		return type;
	}

	@Override
	public List<Node> getChildren() {
		return children(operand, type);
	}
}
