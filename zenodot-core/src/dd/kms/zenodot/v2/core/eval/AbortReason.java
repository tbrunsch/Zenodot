package dd.kms.zenodot.v2.core.eval;

/**
 * Why an execution has been aborted. See {@link ExecutionLimits}.
 */
public enum AbortReason
{
	/**
	 * The timeout of the {@link ExecutionLimits} has been exceeded.
	 */
	TIMEOUT,

	/**
	 * The step limit of the {@link ExecutionLimits} has been exceeded.
	 */
	STEP_LIMIT,

	/**
	 * The thread has been interrupted, e.g. by {@code Future.cancel(true)}.
	 */
	INTERRUPTED
}
