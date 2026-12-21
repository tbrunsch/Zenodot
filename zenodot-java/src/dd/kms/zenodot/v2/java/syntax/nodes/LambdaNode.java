package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * {@code (parameters) -> body}. The body is an expression or a {@link BlockNode}.
 */
public final class LambdaNode extends AbstractNode
{
	private final List<LambdaParameterNode>	parameters;
	private final Node	body;

	public LambdaNode(int start, int end, List<LambdaParameterNode> parameters, Node body) {
		super(start, end);
		this.parameters = Collections.unmodifiableList(new ArrayList<>(parameters));
		this.body = body;
	}

	public List<LambdaParameterNode> getParameters() {
		return parameters;
	}

	public Node getBody() {
		return body;
	}

	@Override
	public List<Node> getChildren() {
		return children(parameters, body);
	}
}
