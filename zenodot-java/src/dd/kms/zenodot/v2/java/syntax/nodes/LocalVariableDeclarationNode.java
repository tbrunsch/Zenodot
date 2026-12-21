package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * {@code [final] Type declarator, ..., declarator;}
 */
public final class LocalVariableDeclarationNode extends AbstractNode
{
	private final boolean	isFinal;
	private final TypeNode	type;
	private final List<VariableDeclaratorNode>	declarators;

	public LocalVariableDeclarationNode(int start, int end, boolean isFinal, TypeNode type, List<VariableDeclaratorNode> declarators) {
		super(start, end);
		this.isFinal = isFinal;
		this.type = type;
		this.declarators = Collections.unmodifiableList(new ArrayList<>(declarators));
	}

	public boolean isFinal() {
		return isFinal;
	}

	public TypeNode getType() {
		return type;
	}

	public List<VariableDeclaratorNode> getDeclarators() {
		return declarators;
	}

	@Override
	public List<Node> getChildren() {
		return children(type, declarators);
	}
}
