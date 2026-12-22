package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.java.api.AbortReason;
import dd.kms.zenodot.v2.java.api.ExecutionAbortedError;
import dd.kms.zenodot.v2.java.api.settings.ExecutionLimits;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Enforces the {@link ExecutionLimits} of one run, or of one call of a script lambda after its run.
 * {@link Context#evaluate(Node, dd.kms.zenodot.v2.java.api.eval.Expectation)} calls {@link #step(String, Node)} for
 * every node. Once a limit has been reached, every further step throws again, so a swallowed
 * {@link ExecutionAbortedError} comes back at the next node. Steps may be taken by several threads, e.g. when a
 * script calls a lambda in a parallel stream.
 */
final class ExecutionBudget
{
	/**
	 * Reading the clock costs more than counting a step, so the timeout is only checked every this many steps
	 */
	private static final int	CLOCK_CHECK_INTERVAL	= 1024;

	static ExecutionBudget start(ExecutionLimits limits) {
		return new ExecutionBudget(limits);
	}

	private final ExecutionLimits			limits;
	private final long						stepLimit;
	private final long						timeoutNanos;
	private final long						startNanos;
	private final boolean					counting;
	private final AtomicLong				steps			= new AtomicLong();
	@Nullable
	private volatile AbortReason			abortReason;
	private volatile boolean				finished;

	private ExecutionBudget(ExecutionLimits limits) {
		this.limits = limits;
		this.stepLimit = limits.getStepLimit().orElse(Long.MAX_VALUE);
		this.timeoutNanos = limits.getTimeout().map(ExecutionBudget::toNanos).orElse(Long.MAX_VALUE);
		this.startNanos = System.nanoTime();
		this.counting = limits.getStepLimit().isPresent() || limits.getTimeout().isPresent();
	}

	private static long toNanos(Duration duration) {
		try {
			return duration.toNanos();
		} catch (ArithmeticException e) {
			return Long.MAX_VALUE;
		}
	}

	/**
	 * A new budget with the same limits, e.g. for a call of a lambda after its run
	 */
	ExecutionBudget restart() {
		return start(limits);
	}

	/**
	 * Marks the end of the run the budget belongs to. Lambdas called afterwards get their own budget.
	 */
	void finish() {
		finished = true;
	}

	boolean isFinished() {
		return finished;
	}

	/**
	 * Called before a node is evaluated. Throws an {@link ExecutionAbortedError} if a limit has been reached or the
	 * thread has been interrupted.
	 */
	void step(String text, Node node) {
		AbortReason reason = abortReason;
		if (reason == null) {
			reason = checkLimits();
			if (reason == null) {
				return;
			}
			abortReason = reason;
		}
		throw new ExecutionAbortedError(reason, text, node.getStart(), describe(reason));
	}

	@Nullable
	private AbortReason checkLimits() {
		// isInterrupted() keeps the flag set, so the host can still see the interruption
		if (Thread.currentThread().isInterrupted()) {
			return AbortReason.INTERRUPTED;
		}
		if (!counting) {
			return null;
		}
		long step = steps.incrementAndGet();
		if (step > stepLimit) {
			return AbortReason.STEP_LIMIT;
		}
		if (step % CLOCK_CHECK_INTERVAL == 1 && System.nanoTime() - startNanos > timeoutNanos) {
			return AbortReason.TIMEOUT;
		}
		return null;
	}

	private String describe(AbortReason reason) {
		switch (reason) {
			case TIMEOUT:		return "Execution aborted: the timeout of " + limits.getTimeout().map(Duration::toMillis).orElse(0L) + " ms has been exceeded";
			case STEP_LIMIT:	return "Execution aborted: the step limit of " + stepLimit + " has been exceeded";
			case INTERRUPTED:	return "Execution aborted: the thread has been interrupted";
			default:			throw new IllegalStateException("Unsupported abort reason: " + reason);
		}
	}
}
