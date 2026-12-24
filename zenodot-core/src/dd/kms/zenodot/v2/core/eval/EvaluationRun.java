package dd.kms.zenodot.v2.core.eval;

import dd.kms.zenodot.v2.core.access.Access;
import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.access.AccessListener;
import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.ErrorNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * One run of an {@link Evaluator} over a syntax tree. Node evaluators get it to evaluate child nodes and to report
 * accesses.
 */
public final class EvaluationRun<C>
{
	private final Evaluator<C>		evaluator;
	private final String			text;
	private final ExecutionBudget	budget;
	@Nullable
	private volatile EvaluationException	denial;

	EvaluationRun(Evaluator<C> evaluator, String text, ExecutionBudget budget) {
		this.evaluator = evaluator;
		this.text = text;
		this.budget = budget;
	}

	/**
	 * Evaluates a node with the node evaluator registered for its class. Each call is a step of the
	 * {@link ExecutionBudget} of the run.
	 *
	 * @throws ExecutionAbortedError if a limit has been reached or the thread has been interrupted
	 * @throws IllegalStateException if no node evaluator is registered for the class of the node
	 */
	@SuppressWarnings("unchecked")
	public Object evaluate(Node node, C context) throws EvaluationException {
		throwIfStopped();
		budget.step(text, node);
		if (node instanceof ErrorNode) {
			throw new EvaluationException(node, ((ErrorNode) node).getMessage());
		}
		Evaluator.NodeEvaluator<Node, C> nodeEvaluator = (Evaluator.NodeEvaluator<Node, C>) evaluator.getNodeEvaluator(node.getClass());
		if (nodeEvaluator == null) {
			// a bug of the language, not an error in the text
			throw new IllegalStateException("No node evaluator is registered for " + node.getClass().getName() + ". The language must call Evaluator.Builder.on() for it.");
		}
		return nodeEvaluator.evaluate(node, context, this);
	}

	/**
	 * A denied access and an abort end the run, even if a node evaluator or the code it calls has caught the exception
	 */
	void throwIfStopped() throws EvaluationException {
		if (denial != null) {
			throw denial;
		}
		budget.throwIfStopped();
	}

	/**
	 * Informs the access listeners before the script accesses {@code construct}, e.g. a function name of the DSL.
	 * A listener blocks the access by throwing an exception. This ends the run.
	 *
	 * @param instance	the object the construct is accessed on, or {@code null}
	 * @throws EvaluationException if a listener blocks the access. The cause is the exception of the listener.
	 */
	public void beforeAccess(Node node, Object construct, AccessKind kind, @Nullable Object instance, Object[] arguments) throws EvaluationException {
		// the code called before can have taken long
		budget.checkTimeout(text, node);
		List<AccessListener> listeners = evaluator.getAccessListeners();
		if (listeners.isEmpty()) {
			return;
		}
		ConstructUse use = new ConstructUse(node.getStart(), node.getEnd(), construct, kind, evaluator.getTags().getTags(construct, false));
		Access access = new Access(use, evaluator.getTags(), instance, Collections.unmodifiableList(Arrays.asList(arguments)));
		for (AccessListener listener : listeners) {
			try {
				listener.beforeAccess(access);
			} catch (Throwable t) {
				denial = new EvaluationException(node, "Access to " + construct + " has been denied: " + t.getMessage(), t);
				throw denial;
			}
		}
	}

	/**
	 * The text whose syntax tree is evaluated
	 */
	public String getText() {
		return text;
	}
}
