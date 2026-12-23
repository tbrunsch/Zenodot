package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.eval.ExecutionAbortedError;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.java.api.eval.NodeException;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.result.ExecutableArgumentInfo;

import java.util.List;

/**
 * Exceptions used for control flow within the interpreter
 */
final class Signals
{
	static class ControlFlowSignal extends RuntimeException
	{
		ControlFlowSignal() {
			super(null, null, false, false);
		}
	}

	/**
	 * Lenient analysis (dynamic typing): a member cannot be found in the declared type of a value that is
	 * not known. The member will be resolved at runtime, so the analysis of the statement stops without
	 * an error.
	 */
	static final class UnresolvableUntilRuntime extends ControlFlowSignal {}

	static final class BreakSignal extends ControlFlowSignal {}

	static final class ContinueSignal extends ControlFlowSignal {}

	static final class ReturnSignal extends ControlFlowSignal
	{
		final Value	value;

		ReturnSignal(Value value) {
			this.value = value;
		}
	}

	static final class YieldSignal extends ControlFlowSignal
	{
		final Value	value;

		YieldSignal(Value value) {
			this.value = value;
		}
	}

	/**
	 * A throwable thrown by the script or by code it called. Scripts can catch it with try/catch.<br>
	 * <br>
	 * An {@link InterruptedException} has cleared the interrupt flag of the thread. The flag is set again so that the
	 * next step aborts the run (see {@link ExecutionBudget}): a script must not be able to ignore a cancellation by
	 * catching the exception.
	 */
	static final class ScriptException extends RuntimeException
	{
		final Node	node;

		ScriptException(Node node, Throwable thrown) {
			super(thrown.toString(), thrown, false, false);
			this.node = node;
			if (thrown instanceof InterruptedException) {
				Thread.currentThread().interrupt();
			}
		}

		Throwable getThrown() {
			return getCause();
		}
	}

	/**
	 * Returns what a script throws if Java code has thrown {@code thrown}. An error or an abort in a lambda that the Java
	 * code has called is no exception of the script, so the script must not be able to catch it.
	 */
	static RuntimeException fromJavaCode(Node node, Throwable thrown) {
		if (thrown instanceof ExecutionAbortedError) {
			throw (ExecutionAbortedError) thrown;
		}
		return thrown instanceof NodeException ? (NodeException) thrown : new ScriptException(node, thrown);
	}

	/**
	 * Evaluation reached a node with a syntax error. The parser has already reported it.
	 */
	static final class SyntaxErrorReached extends NodeException
	{
		SyntaxErrorReached(Node node) {
			super(node, "Syntax error", null);
		}
	}

	/**
	 * The execution would fail with the exception {@code cause}. An analysis that knows values can detect this. It is
	 * reported as {@link dd.kms.zenodot.v2.java.api.EvaluationException}, like the same exception during an execution: it
	 * depends on the current values and not on the text.
	 */
	static class EvaluationFailed extends NodeException
	{
		EvaluationFailed(Node node, Throwable cause) {
			this(node, describe(cause), cause);
		}

		EvaluationFailed(Node node, String message, Throwable cause) {
			super(node, message, cause);
		}

		static String describe(Throwable cause) {
			return "Exception during evaluation: " + cause;
		}
	}

	/**
	 * An access listener has blocked an access. The listener's exception is the cause. It is reported as
	 * {@link dd.kms.zenodot.v2.java.api.EvaluationException}, and scripts cannot catch it.
	 */
	static final class AccessDenied extends EvaluationFailed
	{
		AccessDenied(Node node, String message, Throwable cause) {
			super(node, message, cause);
		}
	}

	/**
	 * A completion provider has found an error, e.g. that members of {@code null} are requested
	 */
	static final class CompletionFailed extends RuntimeException
	{
		final NodeException	error;

		CompletionFailed(NodeException error) {
			super(error.getMessage(), error, false, false);
			this.error = error;
		}
	}

	/**
	 * The completion target has been reached; ends the run
	 */
	static final class CompletionFound extends RuntimeException
	{
		final List<CodeCompletion>		completions;
		@Nullable
		ExecutableArgumentInfo			executableArgumentInfo;

		CompletionFound(List<CodeCompletion> completions) {
			super(null, null, false, false);
			this.completions = completions;
		}
	}
}
