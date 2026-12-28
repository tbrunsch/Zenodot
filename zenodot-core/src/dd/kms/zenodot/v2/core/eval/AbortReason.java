package dd.kms.zenodot.v2.core.eval;

/**
 * Why an execution has been aborted. See {@link ExecutionBudget}.
 */
public enum AbortReason
{
	/**
	 * The timeout of the run has been exceeded.
	 */
	TIMEOUT,

	/**
	 * The thread has been interrupted, e.g. by {@code Future.cancel(true)}.
	 */
	INTERRUPTED
}
