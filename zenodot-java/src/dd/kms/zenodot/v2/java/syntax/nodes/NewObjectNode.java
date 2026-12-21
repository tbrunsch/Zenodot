package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * {@code new Type(arguments)}
 */
public final class NewObjectNode extends AbstractNode
{
	private final TypeNode	type;
	private final List<Node>	arguments;

	public NewObjectNode(int start, int end, TypeNode type, List<Node> arguments) {
		super(start, end);
		this.type = type;
		this.arguments = Collections.unmodifiableList(new ArrayList<>(arguments));
	}

	public TypeNode getType() {
		return type;
	}

	public List<Node> getArguments() {
		return arguments;
	}

	@Override
	public List<Node> getChildren() {
		return children(type, arguments);
	}
}
