package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;

import java.util.List;

/**
 * {@code name[]... = initializer} within a local variable declaration
 */
public final class VariableDeclaratorNode extends AbstractNode
{
	private final NameNode	name;
	private final int	additionalDimensions;
	@Nullable
	private final Node	initializer;

	public VariableDeclaratorNode(int start, int end, NameNode name, int additionalDimensions, @Nullable Node initializer) {
		super(start, end);
		this.name = name;
		this.additionalDimensions = additionalDimensions;
		this.initializer = initializer;
	}

	public NameNode getName() {
		return name;
	}

	public int getAdditionalDimensions() {
		return additionalDimensions;
	}

	@Nullable
	public Node getInitializer() {
		return initializer;
	}

	@Override
	public List<Node> getChildren() {
		return children(name, initializer);
	}
}
