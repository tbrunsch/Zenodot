package dd.kms.zenodot.v2.core.parselets;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A call {@code callee(arg1, ..., argN)}. If the call is introduced by a keyword (e.g. {@code if(c;e1;e2)}),
 * then the callee is a {@link NameNode} for that keyword.
 */
public final class CallNode extends AbstractNode
{
	private final Node			callee;
	private final List<Node>	arguments;

	public CallNode(int start, int end, Node callee, List<Node> arguments) {
		super(start, end);
		this.callee = callee;
		this.arguments = Collections.unmodifiableList(new ArrayList<>(arguments));
	}

	public Node getCallee() {
		return callee;
	}

	public List<Node> getArguments() {
		return arguments;
	}

	@Override
	public List<Node> getChildren() {
		return children(callee, arguments);
	}
}
