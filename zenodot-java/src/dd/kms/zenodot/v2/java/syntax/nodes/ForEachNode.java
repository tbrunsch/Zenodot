package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;

import java.util.List;

/**
 * {@code for (Type name : iterable) body}
 */
public final class ForEachNode extends AbstractNode implements LoopNode
{
	private final boolean	isFinal;
	private final TypeNode	type;
	private final NameNode	name;
	private final Node	iterable;
	private final Node	body;

	public ForEachNode(int start, int end, boolean isFinal, TypeNode type, NameNode name, Node iterable, Node body) {
		super(start, end);
		this.isFinal = isFinal;
		this.type = type;
		this.name = name;
		this.iterable = iterable;
		this.body = body;
	}

	public boolean isFinal() {
		return isFinal;
	}

	public TypeNode getType() {
		return type;
	}

	public NameNode getName() {
		return name;
	}

	public Node getIterable() {
		return iterable;
	}

	@Override
	public Node getBody() {
		return body;
	}

	@Override
	public List<Node> getChildren() {
		return children(type, name, iterable, body);
	}

	@Override
	public boolean canCompleteNormally() {
		return true;
	}
}
