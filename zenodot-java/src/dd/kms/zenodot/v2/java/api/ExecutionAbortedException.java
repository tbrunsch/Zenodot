package dd.kms.zenodot.v2.java.api;

/**
 * The execution has been aborted because a limit has been reached (see
 * {@link dd.kms.zenodot.v2.java.api.settings.ExecutionLimits}) or because the thread has been interrupted. The
 * position is the start of the node that was about to be evaluated. Side effects may have happened. The cause is
 * the {@link ExecutionAbortedError} that ended the run.
 */
public class ExecutionAbortedException extends EvaluationException
{
	private final AbortReason	reason;

	public ExecutionAbortedException(ExecutionAbortedError error) {
		super(error.getExpression(), error.getPosition(), error.getMessage(), error);
		this.reason = error.getReason();
	}

	public AbortReason getReason() {
		return reason;
	}
}
