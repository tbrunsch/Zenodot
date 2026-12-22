package dd.kms.zenodot.v2.java.api;

/**
 * Why an execution has been aborted. See {@link dd.kms.zenodot.v2.java.api.settings.ExecutionLimits}.
 */
public enum AbortReason
{
	/**
	 * The timeout of the {@link dd.kms.zenodot.v2.java.api.settings.ExecutionLimits} has been exceeded.
	 */
	TIMEOUT,

	/**
	 * The step limit of the {@link dd.kms.zenodot.v2.java.api.settings.ExecutionLimits} has been exceeded.
	 */
	STEP_LIMIT,

	/**
	 * The thread has been interrupted, e.g. by {@code Future.cancel(true)}.
	 */
	INTERRUPTED
}
