package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * {@code target.name(arguments)} or, without target, {@code name(arguments)}
 */
public final class MethodCallNode extends AbstractNode
{
	@Nullable
	private final Node	target;
	private final NameNode	name;
	private final List<Node>	arguments;

	public MethodCallNode(int start, int end, @Nullable Node target, NameNode name, List<Node> arguments) {
		super(start, end);
		this.target = target;
		this.name = name;
		this.arguments = Collections.unmodifiableList(new ArrayList<>(arguments));
	}

	@Nullable
	public Node getTarget() {
		return target;
	}

	public NameNode getName() {
		return name;
	}

	public List<Node> getArguments() {
		return arguments;
	}

	@Override
	public List<Node> getChildren() {
		return children(target, name, arguments);
	}
}
