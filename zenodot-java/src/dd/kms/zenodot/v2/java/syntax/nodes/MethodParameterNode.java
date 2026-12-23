package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;

import java.util.List;

/**
 * A parameter of a method declared in a script: {@code [final] Type name} or {@code [final] Type... name}
 */
public final class MethodParameterNode extends AbstractNode
{
	private final boolean	isFinal;
	private final TypeNode	type;
	private final boolean	isVarArgs;
	private final NameNode	name;

	public MethodParameterNode(int start, int end, boolean isFinal, TypeNode type, boolean isVarArgs, NameNode name) {
		super(start, end);
		this.isFinal = isFinal;
		this.type = type;
		this.isVarArgs = isVarArgs;
		this.name = name;
	}

	public boolean isFinal() {
		return isFinal;
	}

	/**
	 * The declared type; for {@code Type... name}, this is the type of the elements
	 */
	public TypeNode getType() {
		return type;
	}

	public boolean isVarArgs() {
		return isVarArgs;
	}

	public NameNode getName() {
		return name;
	}

	@Override
	public List<Node> getChildren() {
		return children(type, name);
	}
}
