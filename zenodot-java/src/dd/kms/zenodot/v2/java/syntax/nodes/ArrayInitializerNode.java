package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * {@code { e1, ..., en }}
 */
public final class ArrayInitializerNode extends AbstractNode
{
	private final List<Node>	elements;

	public ArrayInitializerNode(int start, int end, List<Node> elements) {
		super(start, end);
		this.elements = Collections.unmodifiableList(new ArrayList<>(elements));
	}

	public List<Node> getElements() {
		return elements;
	}

	@Override
	public List<Node> getChildren() {
		return children(elements);
	}
}
