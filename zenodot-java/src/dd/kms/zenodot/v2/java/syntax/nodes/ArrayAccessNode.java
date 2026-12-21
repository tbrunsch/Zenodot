package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.List;

/**
 * {@code array[index]}
 */
public final class ArrayAccessNode extends AbstractNode
{
	private final Node	array;
	private final Node	index;

	public ArrayAccessNode(int start, int end, Node array, Node index) {
		super(start, end);
		this.array = array;
		this.index = index;
	}

	public Node getArray() {
		return array;
	}

	public Node getIndex() {
		return index;
	}

	@Override
	public List<Node> getChildren() {
		return children(array, index);
	}
}
