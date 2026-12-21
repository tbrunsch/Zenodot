package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.List;

/**
 * {@code (Type) operand}
 */
public final class CastNode extends AbstractNode
{
	private final TypeNode	type;
	private final Node	operand;

	public CastNode(int start, int end, TypeNode type, Node operand) {
		super(start, end);
		this.type = type;
		this.operand = operand;
	}

	public TypeNode getType() {
		return type;
	}

	public Node getOperand() {
		return operand;
	}

	@Override
	public List<Node> getChildren() {
		return children(type, operand);
	}
}
