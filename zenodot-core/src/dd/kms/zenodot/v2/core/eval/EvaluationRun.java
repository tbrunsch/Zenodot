package dd.kms.zenodot.v2.core.eval;

import dd.kms.zenodot.v2.core.access.Access;
import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;

/**
 * One run of an {@link Evaluator} over a syntax tree. Node evaluators get it to evaluate child nodes and to report
 * accesses.
 */
public final class EvaluationRun<C>
{
	private final Evaluator<C>		evaluator;
	private final String			text;
	private final RunGuard			guard;
	private final AccessNotifier	notifier;
	@Nullable
	private volatile EvaluationException	denial;

	EvaluationRun(Evaluator<C> evaluator, String text, RunGuard guard) {
		this.evaluator = evaluator;
		this.text = text;
		this.guard = guard;
		this.notifier = new AccessNotifier(text, evaluator.getTags(), evaluator.getAccessTargets(), evaluator.getAccessListeners());
	}

	/**
	 * Evaluates a node with the node evaluator registered for its class. Each call is a step of the
	 * {@link RunGuard} of the run.
	 *
	 * @throws ExecutionAbortedError if the timeout has been exceeded or the thread has been interrupted
	 * @throws IllegalStateException if no node evaluator is registered for the class of the node
	 */
	@SuppressWarnings("unchecked")
	public Object evaluate(Node node, C context) throws EvaluationException {
		throwIfStopped();
		guard.step(text, node);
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
		guard.throwIfStopped();
	}

	/**
	 * Like {@link #beforeAccess(Node, Node, Object, AccessKind, Object, Object[])} if {@code node} is the whole expression
	 */
	public void beforeAccess(Node node, Object construct, AccessKind kind, @Nullable Object instance, Object[] arguments) throws EvaluationException {
		beforeAccess(node, node, construct, kind, instance, arguments);
	}

	/**
	 * Informs the access listeners before the script accesses {@code construct}, e.g. a function name of the DSL.
	 * A listener blocks the access by throwing an exception. This ends the run.
	 *
	 * @param node			the part of the text that names the construct, e.g. {@code sqrt} in {@code sqrt(2)}. Errors refer to it.
	 * @param expression	the whole expression, e.g. {@code sqrt(2)}, see {@link Access#getExpression()}
	 * @param instance	the object the construct is accessed on, or {@code null}
	 * @throws EvaluationException if a listener blocks the access. The cause is the exception of the listener.
	 */
	public void beforeAccess(Node node, Node expression, Object construct, AccessKind kind, @Nullable Object instance, Object[] arguments) throws EvaluationException {
		// the code called before can have taken long
		guard.checkTimeout(text, node);
		notifier.beforeAccess(guard, node, expression, construct, kind, instance, arguments, (message, cause) -> denial = new EvaluationException(node, message, cause));
	}

	/**
	 * The text whose syntax tree is evaluated
	 */
	public String getText() {
		return text;
	}
}
