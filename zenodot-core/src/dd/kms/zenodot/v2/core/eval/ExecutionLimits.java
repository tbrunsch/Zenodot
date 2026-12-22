package dd.kms.zenodot.v2.core.eval;

import java.time.Duration;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Limits for one run of an evaluation, enforced by an {@link ExecutionBudget}. When a limit is reached, the run is
 * aborted with an {@link ExecutionAbortedError}.<br>
 * <br>
 * A step is the evaluation of one node of the syntax tree, e.g. {@code i < 10} counts as three steps. The limits
 * are only checked between steps: a call of a Java method that blocks or runs long is not stopped by the timeout.
 * To stop it as well, run the script in its own thread and interrupt it, e.g. with {@code Future.cancel(true)}.
 * Independent of these limits, a run is aborted when its thread is interrupted.
 */
public final class ExecutionLimits
{
	public static final ExecutionLimits	NONE	= new ExecutionLimits(Optional.empty(), OptionalLong.empty());

	private final Optional<Duration>	timeout;
	private final OptionalLong			stepLimit;

	public ExecutionLimits(Optional<Duration> timeout, OptionalLong stepLimit) {
		if (timeout.isPresent() && timeout.get().isNegative()) {
			throw new IllegalArgumentException("The timeout must not be negative");
		}
		if (stepLimit.isPresent() && stepLimit.getAsLong() < 0) {
			throw new IllegalArgumentException("The step limit must not be negative");
		}
		this.timeout = timeout;
		this.stepLimit = stepLimit;
	}

	public Optional<Duration> getTimeout() {
		return timeout;
	}

	public OptionalLong getStepLimit() {
		return stepLimit;
	}
}
