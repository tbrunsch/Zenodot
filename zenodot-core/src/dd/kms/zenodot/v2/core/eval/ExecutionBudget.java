package dd.kms.zenodot.v2.core.eval;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Ends a run when its timeout is exceeded or its thread is interrupted. A run is e.g. a run of the {@link Evaluator} or of the Java
 * interpreter, or one call of a script lambda after its run. The evaluation calls {@link #step(String, Node)}
 * before every node of the syntax tree.<br>
 * <br>
 * The budget remembers what has stopped the run: an abort, or a failure the evaluation passes to {@link #stop}, e.g. a
 * denied access. Every further step throws it again, and {@link #throwIfStopped()} does so at the end of the run. So
 * neither the script nor the code it calls can swallow it. Steps may be taken by several threads, e.g. when a
 * script calls a lambda in a parallel stream.<br>
 * <br>
 * The timeout is only checked between steps, so it does not stop called code that blocks or runs long.
 */
public final class ExecutionBudget
{
	/**
	 * Reading the clock costs more than counting a step, so the timeout is only checked every this many steps and after
	 * calls (see {@link #checkTimeout})
	 */
	private static final int	CLOCK_CHECK_INTERVAL	= 16;

	/**
	 * @param timeout	the time the run may take, unlimited if it is empty
	 */
	public static ExecutionBudget start(Optional<Duration> timeout) {
		return new ExecutionBudget(timeout);
	}

	/**
	 * Returns {@code timeout} if it is valid
	 *
	 * @throws IllegalArgumentException if it is not positive
	 */
	public static Duration checkIsValid(Duration timeout) {
		if (timeout.isNegative() || timeout.isZero()) {
			throw new IllegalArgumentException("The timeout must be positive, but is " + timeout);
		}
		return timeout;
	}

	private final Optional<Duration>		timeout;
	private final long						timeoutNanos;
	private final long						startNanos;
	private final AtomicLong				steps			= new AtomicLong();
	@Nullable
	private volatile Throwable				stopCause;
	private volatile boolean				finished;

	private ExecutionBudget(Optional<Duration> timeout) {
		this.timeout = timeout;
		this.timeoutNanos = timeout.map(ExecutionBudget::toNanos).orElse(Long.MAX_VALUE);
		this.startNanos = System.nanoTime();
	}

	private static long toNanos(Duration duration) {
		try {
			return duration.toNanos();
		} catch (ArithmeticException e) {
			return Long.MAX_VALUE;
		}
	}

	/**
	 * A new budget with the same timeout, e.g. for a call of a lambda after its run
	 */
	public ExecutionBudget restart() {
		return start(timeout);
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
	 * Called before a node is evaluated. Throws an {@link ExecutionAbortedError} if the timeout has been exceeded or
	 * the thread has been interrupted.
	 */
	public void step(String text, Node node) {
		throwIfStopped();
		AbortReason reason = findAbortReason();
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
	private AbortReason findAbortReason() {
		// isInterrupted() keeps the flag set, so the host can still see the interruption
		if (Thread.currentThread().isInterrupted()) {
			return AbortReason.INTERRUPTED;
		}
		return timeout.isPresent() && steps.incrementAndGet() % CLOCK_CHECK_INTERVAL == 1 && isTimeoutExceeded() ? AbortReason.TIMEOUT : null;
	}

	private boolean isTimeoutExceeded() {
		return timeoutNanos != Long.MAX_VALUE && System.nanoTime() - startNanos > timeoutNanos;
	}

	private String describe(AbortReason reason) {
		switch (reason) {
			case TIMEOUT:		return "Execution aborted: the timeout of " + timeout.map(Duration::toMillis).orElse(0L) + " ms has been exceeded";
			case INTERRUPTED:	return "Execution aborted: the thread has been interrupted";
			default:			throw new IllegalStateException("Unsupported abort reason: " + reason);
		}
	}
}
