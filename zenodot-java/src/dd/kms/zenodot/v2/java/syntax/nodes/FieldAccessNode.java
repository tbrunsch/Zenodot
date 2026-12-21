package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;

import java.util.List;

/**
 * {@code target.name}. The target may be an expression, a class or a package; the resolver classifies it (JLS 6.5.2).
 */
public final class FieldAccessNode extends AbstractNode
{
	private final Node	target;
	private final NameNode	name;

	public FieldAccessNode(int start, int end, Node target, NameNode name) {
		super(start, end);
		this.target = target;
		this.name = name;
	}

	public Node getTarget() {
		return target;
	}

	public NameNode getName() {
		return name;
	}

	@Override
	public List<Node> getChildren() {
		return children(target, name);
	}
}
