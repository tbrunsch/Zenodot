package dd.kms.zenodot.v2.core.eval;

import dd.kms.zenodot.v2.core.access.AccessListener;
import dd.kms.zenodot.v2.core.access.AccessTargets;
import dd.kms.zenodot.v2.core.access.Tags;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parser.Diagnostics;
import dd.kms.zenodot.v2.core.parser.ParseResult;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A simple tree-walking evaluator for DSLs. It dispatches each node to the {@link NodeEvaluator} registered
 * for the node's class. {@code C} is the evaluation context, e.g. a {@link Scope} of variables.<br>
 * <br>
 * Each call of {@link #evaluate(ParseResult, Object)} is one {@link EvaluationRun} with its own
 * {@link RunGuard}. Node evaluators evaluate child nodes with {@link EvaluationRun#evaluate(Node, Object)},
 * which checks the guard, and report accesses with
 * {@link EvaluationRun#beforeAccess}.
 */
public final class Evaluator<C>
{
	public static <C> Builder<C> builder() {
		return new Builder<>();
	}

	private final Map<Class<? extends Node>, NodeEvaluator<?, C>>	nodeEvaluators;
	private final Optional<Duration>								timeout;
	private final List<AccessListener>								accessListeners;
	private final Tags												tags;
	private final AccessTargets										accessTargets;

	private Evaluator(Builder<C> builder) {
		this.nodeEvaluators = new HashMap<>(builder.nodeEvaluators);
		this.timeout = builder.timeout;
		this.accessListeners = Collections.unmodifiableList(new ArrayList<>(builder.accessListeners));
		this.tags = builder.tags;
		this.accessTargets = builder.accessTargets;
	}

	/**
	 * Evaluates the syntax tree of {@code parseResult} in one run. Check {@link ParseResult#hasSyntaxErrors()} before: the tree
	 * of a text with syntax errors is incomplete, so its evaluation could return a wrong result or stop halfway.
	 *
	 * @throws IllegalArgumentException if the text has syntax errors
	 * @throws EvaluationException if a node evaluator throws it, if an access listener blocks an access, or if the evaluation
	 * exceeds the stack, e.g. because the text is nested too deeply
	 * @throws ExecutionAbortedError if the timeout has been exceeded or the thread has been interrupted
	 */
	public Object evaluate(ParseResult parseResult, C context) throws EvaluationException {
		if (parseResult.hasSyntaxErrors()) {
			throw new IllegalArgumentException("A text with syntax errors cannot be evaluated: " + Diagnostics.selectReported(parseResult.getSyntaxErrors()));
		}
		return RunGuard.run(timeout, guard -> {
			EvaluationRun<C> run = new EvaluationRun<>(this, parseResult.getText(), guard);
			try {
				return run.evaluate(parseResult.getRoot(), context);
			} catch (StackOverflowError e) {
				throw new EvaluationException(parseResult.getRoot(), Diagnostics.NESTED_TOO_DEEPLY, e);
			} finally {
				// replaces any other result or exception
				run.throwIfStopped();
				guard.checkTimeout(parseResult.getText(), parseResult.getRoot());
			}
		});
	}

	NodeEvaluator<?, C> getNodeEvaluator(Class<? extends Node> nodeClass) {
		return nodeEvaluators.get(nodeClass);
	}

	List<AccessListener> getAccessListeners() {
		return accessListeners;
	}

	Tags getTags() {
		return tags;
	}

	AccessTargets getAccessTargets() {
		return accessTargets;
	}

	/**
	 * Computes the value of a node. It evaluates child nodes with {@link EvaluationRun#evaluate(Node, Object)}, and throws an
	 * {@link EvaluationException} with the node that is wrong if there is an error in the text. Other exceptions reach the caller of
	 * the evaluator unchanged.
	 *
	 * @param <N>	the class of the node
	 * @param <C>	what the language passes from node to node, e.g. a {@link Scope} with the variables
	 */
	@FunctionalInterface
	public interface NodeEvaluator<N extends Node, C>
	{
		Object evaluate(N node, C context, EvaluationRun<C> run) throws EvaluationException;
	}

	public static final class Builder<C>
	{
		private final Map<Class<? extends Node>, NodeEvaluator<?, C>>	nodeEvaluators	= new HashMap<>();
		private Optional<Duration>										timeout			= Optional.empty();
		private final List<AccessListener>								accessListeners	= new ArrayList<>();
		private Tags													tags			= Tags.NONE;
		private AccessTargets											accessTargets	= AccessTargets.NONE;

		/**
		 * Registers how nodes of the class {@code nodeClass} are evaluated. It replaces an earlier registration for the same class.
		 * Subclasses are not included.
		 */
		public <N extends Node> Builder<C> on(Class<N> nodeClass, NodeEvaluator<N, C> nodeEvaluator) {
			nodeEvaluators.put(nodeClass, nodeEvaluator);
			return this;
		}

		/**
		 * Sets the time every run may take. By default, it is not limited. See {@link RunGuard} for what a timeout can stop
		 * and what not.
		 *
		 * @throws IllegalArgumentException if {@code timeout} is not positive
		 */
		public Builder<C> timeout(Duration timeout) {
			this.timeout = Optional.of(RunGuard.checkIsValid(timeout));
			return this;
		}

		/**
		 * Adds a listener that node evaluators inform with {@link EvaluationRun#beforeAccess}
		 */
		public Builder<C> accessListener(AccessListener listener) {
			accessListeners.add(listener);
			return this;
		}

		/**
		 * Sets the tags the access listeners get with each access
		 */
		public Builder<C> tags(Tags tags) {
			this.tags = tags;
			return this;
		}

		/**
		 * Sets which accesses cause others depending on their values. The access listeners are informed about these, too.
		 */
		public Builder<C> accessTargets(AccessTargets accessTargets) {
			this.accessTargets = accessTargets;
			return this;
		}

		public Evaluator<C> build() {
			return new Evaluator<>(this);
		}
	}
}
