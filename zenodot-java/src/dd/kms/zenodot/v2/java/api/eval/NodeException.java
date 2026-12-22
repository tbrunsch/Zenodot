package dd.kms.zenodot.v2.java.api.eval;

import dd.kms.zenodot.v2.core.nodes.Node;

/**
 * An error found while resolving or evaluating a node, e.g. an unknown field. Create it with
 * {@link EvaluationContext#error(Node, String)}. Node handlers throw it during a run; the interpreter collects these
 * errors and reports them to API users as {@link dd.kms.zenodot.v2.java.api.SemanticException}.
 */
public class NodeException extends RuntimeException
{
	private final Node	node;

	public NodeException(Node node, String message, Throwable cause) {
		super(message, cause);
		this.node = node;
	}

	public Node getNode() {
		return node;
	}
}
