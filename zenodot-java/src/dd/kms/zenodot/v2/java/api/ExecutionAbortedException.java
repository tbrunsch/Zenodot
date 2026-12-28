package dd.kms.zenodot.v2.java.api;

import dd.kms.zenodot.v2.core.eval.AbortReason;
import dd.kms.zenodot.v2.core.eval.ExecutionAbortedError;

/**
 * The execution has been aborted because its timeout has been exceeded (see
 * {@link dd.kms.zenodot.v2.core.eval.ExecutionBudget}) or because the thread has been interrupted. The
 * position is the start of the node that was about to be evaluated. Side effects may have happened. The cause is
 * the {@link ExecutionAbortedError} that ended the run.<br>
 * <br>
 * A lambda created by a script or by a {@link LambdaExpressionParser} throws the {@link ExecutionAbortedError}
 * unchanged when it is called after the run that created it, because the functional method cannot throw a checked
 * exception. If it fails otherwise, it throws a {@link LambdaExecutionException}.
 */
public class ExecutionAbortedException extends EvaluationException
{
	private final AbortReason	reason;

	public ExecutionAbortedException(ExecutionAbortedError error) {
		super(error.getText(), error.getPosition(), error.getMessage(), error);
		this.reason = error.getReason();
	}

	public AbortReason getReason() {
		return reason;
	}
}
