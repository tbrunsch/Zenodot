package dd.kms.zenodot.v2.core.eval;

import dd.kms.zenodot.v2.core.nodes.ErrorNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.HashMap;
import java.util.Map;

/**
 * A simple tree-walking evaluator for DSLs. It dispatches each node to the {@link NodeEvaluator} registered
 * for the node's class. {@code C} is the evaluation context, e.g. a {@link Scope} of variables.
 */
public final class Evaluator<C>
{
	public static <C> Builder<C> builder() {
		return new Builder<>();
	}

	private final Map<Class<? extends Node>, NodeEvaluator<?, C>>	nodeEvaluators;

	private Evaluator(Map<Class<? extends Node>, NodeEvaluator<?, C>> nodeEvaluators) {
		this.nodeEvaluators = new HashMap<>(nodeEvaluators);
	}

	@SuppressWarnings("unchecked")
	public Object evaluate(Node node, C context) throws EvaluationException {
		if (node instanceof ErrorNode) {
			throw new EvaluationException(node, ((ErrorNode) node).getMessage());
		}
		NodeEvaluator<Node, C> nodeEvaluator = (NodeEvaluator<Node, C>) nodeEvaluators.get(node.getClass());
		if (nodeEvaluator == null) {
			throw new EvaluationException(node, "Cannot evaluate " + node.getClass().getSimpleName());
		}
		return nodeEvaluator.evaluate(node, context, this);
	}

	@FunctionalInterface
	public interface NodeEvaluator<N extends Node, C>
	{
		Object evaluate(N node, C context, Evaluator<C> evaluator) throws EvaluationException;
	}

	public static final class Builder<C>
	{
		private final Map<Class<? extends Node>, NodeEvaluator<?, C>>	nodeEvaluators	= new HashMap<>();

		public <N extends Node> Builder<C> on(Class<N> nodeClass, NodeEvaluator<N, C> nodeEvaluator) {
			nodeEvaluators.put(nodeClass, nodeEvaluator);
			return this;
		}

		public Evaluator<C> build() {
			return new Evaluator<>(nodeEvaluators);
		}
	}
}
