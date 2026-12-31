package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;

import java.util.List;

/**
 * {@code operand instanceof Type} or, with a pattern (Java 16), {@code operand instanceof [final] Type variable}
 */
public final class InstanceOfNode extends AbstractNode
{
	private final Node	operand;
	private final TypeNode	type;
	@Nullable
	private final NameNode	variable;
	private final boolean	variableFinal;

	public InstanceOfNode(int start, int end, Node operand, TypeNode type, @Nullable NameNode variable, boolean variableFinal) {
		super(start, end);
		this.operand = operand;
		this.type = type;
		this.variable = variable;
		this.variableFinal = variableFinal;
	}

	public Node getOperand() {
		return operand;
	}

	public TypeNode getType() {
		return type;
	}

	/**
	 * The variable of the pattern, or {@code null} if only the type is checked
	 */
	@Nullable
	public NameNode getVariable() {
		return variable;
	}

	public boolean isVariableFinal() {
		return variableFinal;
	}

	@Override
	public List<Node> getChildren() {
		return children(operand, type, variable);
	}
}
