package dd.kms.zenodot.v2.core.eval;

import dd.kms.zenodot.v2.core.nodes.Node;

/**
 * An error while evaluating a node
 */
public class EvaluationException extends Exception
{
	private final Node	node;

	public EvaluationException(Node node, String message) {
		this(node, message, null);
	}

	public EvaluationException(Node node, String message, Throwable cause) {
		super(message, cause);
		this.node = node;
	}

	public Node getNode() {
		return node;
	}
}
