package dd.kms.zenodot.v2.core.eval;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Enforces the {@link ExecutionLimits} of one run, e.g. of a run of the {@link Evaluator} or of the Java
 * interpreter, or of one call of a script lambda after its run. The evaluation calls {@link #step(String, Node)}
 * before every node.<br>
 * <br>
 * The budget remembers what has stopped the run: a limit, or a failure the evaluation passes to {@link #stop}, e.g. a
 * denied access. Every further step throws it again, and {@link #throwIfStopped()} does so at the end of the run. So
 * neither the script nor the code it calls can swallow it. Steps may be taken by several threads, e.g. when a
 * script calls a lambda in a parallel stream.
 */
public final class ExecutionBudget
{
	/**
	 * Reading the clock costs more than counting a step, so the timeout is only checked every this many steps and after
	 * calls (see {@link #checkTimeout})
	 */
	private static final int	CLOCK_CHECK_INTERVAL	= 16;

	public static ExecutionBudget start(ExecutionLimits limits) {
		return new ExecutionBudget(limits);
	}

	private final ExecutionLimits			limits;
	private final long						stepLimit;
	private final long						timeoutNanos;
	private final long						startNanos;
	private final boolean					counting;
	private final AtomicLong				steps			= new AtomicLong();
	@Nullable
	private volatile Throwable				stopCause;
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
	public ExecutionBudget restart() {
		return start(limits);
	}

	/**
	 * Marks the end of the run the budget belongs to. Lambdas called afterwards get their own budget.
	 */
	public void finish() {
		finished = true;
	}

	public boolean isFinished() {
		return finished;
	}

	/**
	 * Called before a node is evaluated. Throws an {@link ExecutionAbortedError} if a limit has been reached or the
	 * thread has been interrupted.
	 */
	public void step(String text, Node node) {
		throwIfStopped();
		AbortReason reason = checkLimits();
		if (reason != null) {
			throw abort(reason, text, node);
		}
	}

	/**
	 * Called after code outside of the script has been called, e.g. a Java method. Such a call takes only one step, but
	 * can take any time.
	 */
	public void checkTimeout(String text, Node node) {
		throwIfStopped();
		if (isTimeoutExceeded()) {
			throw abort(AbortReason.TIMEOUT, text, node);
		}
	}

	private ExecutionAbortedError abort(AbortReason reason, String text, Node node) {
		return stop(new ExecutionAbortedError(reason, text, node.getStart(), describe(reason)));
	}

	/**
	 * Stops the run because of {@code cause}, an unchecked exception or error, and returns it. If the run has already been
	 * stopped, then the first cause remains the one that is thrown again.
	 */
	public synchronized <T extends Throwable> T stop(T cause) {
		if (!(cause instanceof RuntimeException || cause instanceof Error)) {
			throw new IllegalArgumentException("Checked exceptions cannot be thrown by each step", cause);
		}
		if (stopCause == null) {
			stopCause = cause;
		}
		return cause;
	}

	/**
	 * Throws what has stopped the run, if anything
	 */
	public void throwIfStopped() {
		Throwable cause = stopCause;
		if (cause instanceof RuntimeException) {
			throw (RuntimeException) cause;
		}
		if (cause != null) {
			throw (Error) cause;
		}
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
		return step % CLOCK_CHECK_INTERVAL == 1 && isTimeoutExceeded() ? AbortReason.TIMEOUT : null;
	}

	private boolean isTimeoutExceeded() {
		return timeoutNanos != Long.MAX_VALUE && System.nanoTime() - startNanos > timeoutNanos;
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
