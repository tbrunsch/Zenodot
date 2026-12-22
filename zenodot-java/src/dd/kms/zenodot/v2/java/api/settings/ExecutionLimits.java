package dd.kms.zenodot.v2.java.api.settings;

import com.google.common.base.Preconditions;

import java.time.Duration;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Limits for every run of the interpreter and for every call of a script lambda after the run that created it. A
 * call of a parser method (e.g. {@code execute}, {@code getCompletions}) usually consists of one run; {@code evaluate}
 * and {@code execute} run an analysis before the execution unless the evaluation mode is
 * {@link EvaluationMode#DYNAMIC_TYPING}. Each run gets the full limits. The analysis evaluates each node about once,
 * so it takes few steps compared to the execution. When a limit is reached, the run is aborted with an
 * {@link dd.kms.zenodot.v2.java.api.ExecutionAbortedException} (or an
 * {@link dd.kms.zenodot.v2.java.api.ExecutionAbortedError} from a lambda called later).<br>
 * <br>
 * A step is the evaluation of one node of the syntax tree, e.g. {@code i < 10} counts as three steps. The limits
 * are only checked between steps: a call of a Java method that blocks or runs long is not stopped by the timeout.
 * To stop it as well, run the script in its own thread and interrupt it, e.g. with {@code Future.cancel(true)}.
 * Independent of these limits, the interpreter aborts a run when its thread is interrupted.
 */
public final class ExecutionLimits
{
	public static final ExecutionLimits	NONE	= new ExecutionLimits(Optional.empty(), OptionalLong.empty());

	private final Optional<Duration>	timeout;
	private final OptionalLong			stepLimit;

	public ExecutionLimits(Optional<Duration> timeout, OptionalLong stepLimit) {
		timeout.ifPresent(t -> Preconditions.checkArgument(!t.isNegative(), "The timeout must not be negative"));
		stepLimit.ifPresent(l -> Preconditions.checkArgument(l >= 0, "The step limit must not be negative"));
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
