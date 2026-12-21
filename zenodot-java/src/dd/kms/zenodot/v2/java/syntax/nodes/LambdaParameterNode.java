package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;

import java.util.List;

/**
 * A lambda parameter with optional explicit type
 */
public final class LambdaParameterNode extends AbstractNode
{
	@Nullable
	private final TypeNode	type;
	private final NameNode	name;

	public LambdaParameterNode(int start, int end, @Nullable TypeNode type, NameNode name) {
		super(start, end);
		this.type = type;
		this.name = name;
	}

	@Nullable
	public TypeNode getType() {
		return type;
	}

	public NameNode getName() {
		return name;
	}

	@Override
	public List<Node> getChildren() {
		return children(type, name);
	}
}
