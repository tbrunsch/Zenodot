package dd.kms.zenodot.v2.java.api.eval;

import dd.kms.zenodot.v2.core.nodes.Node;

/**
 * A semantic error found while resolving or evaluating a node, e.g. an unknown field. Create it with
 * {@link EvaluationContext#error(Node, String)}.
 */
public class SemanticException extends RuntimeException
{
	private final Node	node;

	public SemanticException(Node node, String message, Throwable cause) {
		super(message, cause);
		this.node = node;
	}

	public Node getNode() {
		return node;
	}
}
