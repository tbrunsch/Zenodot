package dd.kms.zenodot.v2.core.eval;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.Future;

/**
 * Ends a run when its timeout is exceeded or its thread is interrupted. A run is e.g. a run of the {@link Evaluator} or of the Java
 * interpreter, or one call of a script lambda after its run. The evaluation calls {@link #step(String, Node)}
 * before every node of the syntax tree, and the parser {@link #step(String, int)} before every token.<br>
 * <br>
 * The guard remembers what has stopped the run: an abort, or a failure the evaluation passes to {@link #stop}, e.g. a
 * denied access. Every further step throws it again, and {@link #throwIfStopped()} does so at the end of the run. So
 * neither the script nor the code it calls can swallow it. Steps may be taken by several threads, e.g. when a
 * script calls a lambda in a parallel stream.<br>
 * <br>
 * <b>Timeout:</b> when it is exceeded, a watchdog interrupts the thread of the run. This also ends called code that blocks, e.g.
 * {@code Thread.sleep()}, and it is the same as if the host interrupts the thread itself, e.g. with {@code Future.cancel(true)}.
 * The interrupt flag is cleared at the end of the run. Limits:
 * <ul>
 *     <li>Called code that ignores interrupts runs to its end. The run ends after it. This includes harmless-looking methods, e.g.
 *         {@code Pattern.matches()} with a malicious pattern or {@code BigInteger.pow()} with a large exponent. Waiting for a lock that another thread holds
 *         ({@code synchronized}) ignores interrupts, too.</li>
 *     <li>If the interrupt hits a read or write access to a {@link java.nio.channels.FileChannel} or another
 *         {@link java.nio.channels.InterruptibleChannel}, then Java closes the channel, also for the host.</li>
 *     <li>If a script in the AWT thread opens a modal dialog, then the interrupt ends the event processing of the dialog. Do not
 *         set a timeout for such scripts. It would also count the time the user needs to answer.</li>
 * </ul>
 * The time of access listeners does not count (see {@link #pauseTimeout}), so they can ask the user, also in a dialog.
 */
public final class RunGuard
{
	/**
	 * What happens in a run
	 *
	 * @param <T>	the type of the result
	 * @param <E>	the type of the checked exceptions, inferred by the compiler
	 */
	@FunctionalInterface
	public interface Body<T, E extends Throwable>
	{
		T run(RunGuard guard) throws E;
	}

	/**
	 * Executes a run in the current thread and returns its result. The run ends with {@code body}, also if it throws an exception:
	 * the timeout does not interrupt the thread anymore, and lambdas called afterwards need a run of their own.
	 *
	 * @param timeout	the time the run may take, unlimited if it is empty
	 * @param body		gets the guard of the run
	 */
	public static <T, E extends Throwable> T run(Optional<Duration> timeout, Body<T, E> body) throws E {
		RunGuard guard = new RunGuard(timeout);
		try {
			guard.startWatchdog();
			return body.run(guard);
		} finally {
			guard.finish();
		}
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
	private final Thread					runThread	= Thread.currentThread();
	@Nullable
	private Future<?>						alarm;
	private long							alarmStart;
	private long							remainingNanos;
	private int								numPauses;
	private volatile boolean				timeoutExceeded;
	@Nullable
	private volatile Throwable				stopCause;
	private volatile boolean				finished;

	private RunGuard(Optional<Duration> timeout) {
		this.timeout = timeout;
		this.remainingNanos = timeout.map(Watchdog::toNanos).orElse(0L);
	}

	private synchronized void startWatchdog() {
		if (timeout.isPresent()) {
			alarmStart = System.nanoTime();
			alarm = Watchdog.schedule(this::onTimeout, remainingNanos);
		}
	}

	/**
	 * Executes code of the host whose time does not count, e.g. an access listener that waits for an answer of the user. The time that is left
	 * continues afterwards. If the run has several threads, then it stands still for all of them as long as one thread is in this method.
	 *
	 * @param node	the node that is being evaluated
	 * @throws ExecutionAbortedError if the timeout has been exceeded before. The code is not executed then.
	 */
	public <T, E extends Throwable> T pauseTimeout(String text, Node node, Body<T, E> body) throws E {
		startPause();
		try {
			// the interrupt of the watchdog would disturb the code. During the pause, it cannot come anymore.
			checkTimeout(text, node);
			return body.run(this);
		} finally {
			endPause();
		}
	}

	private synchronized void startPause() {
		if (numPauses++ == 0 && alarm != null) {
			alarm.cancel(false);
			remainingNanos = Math.max(0, remainingNanos - (System.nanoTime() - alarmStart));
		}
	}

	private synchronized void endPause() {
		if (--numPauses == 0 && !finished && !timeoutExceeded) {
			startWatchdog();
		}
	}

	/**
	 * Called in the thread of the {@link Watchdog}. The run is marked before the interrupt, so it also ends if the called code
	 * swallows the interrupt.
	 */
	private synchronized void onTimeout() {
		// an alarm that was already about to come when it was cancelled does not count
		if (!finished && numPauses == 0) {
			timeoutExceeded = true;
			runThread.interrupt();
		}
	}

	/**
	 * Clears the interrupt flag if the watchdog has set it. The method is synchronized with {@link #onTimeout()}, so the thread is
	 * never interrupted after the run.
	 */
	private synchronized void finish() {
		finished = true;
		if (alarm != null) {
			alarm.cancel(false);
		}
		if (timeoutExceeded) {
			Thread.interrupted();
		}
	}

	/**
	 * Whether the run has ended
	 */
	public boolean isFinished() {
		return finished;
	}

	/**
	 * Called before a node is evaluated. Throws an {@link ExecutionAbortedError} if the timeout has been exceeded or
	 * the thread has been interrupted.
	 */
	public void step(String text, Node node) {
		step(text, node.getStart());
	}

	/**
	 * Like {@link #step(String, Node)}, but for work without a node, e.g. that of the parser
	 */
	public void step(String text, int position) {
		throwIfStopped();
		AbortReason reason = findAbortReason();
		if (reason != null) {
			throw abort(reason, text, position);
		}
	}

	/**
	 * Called after code outside of the script has been called, e.g. a Java method. Such a call takes only one step, but
	 * can take any time.
	 */
	public void checkTimeout(String text, Node node) {
		throwIfStopped();
		if (timeoutExceeded) {
			throw abort(AbortReason.TIMEOUT, text, node.getStart());
		}
	}

	private ExecutionAbortedError abort(AbortReason reason, String text, int position) {
		return stop(new ExecutionAbortedError(reason, text, position, describe(reason)));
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
		boolean interrupted = Thread.currentThread().isInterrupted();
		// must be read after the interrupt flag: onTimeout() sets it before, so its interrupt is never taken for one of the host
		if (timeoutExceeded) {
			return AbortReason.TIMEOUT;
		}
		return interrupted ? AbortReason.INTERRUPTED : null;
	}

	private String describe(AbortReason reason) {
		switch (reason) {
			case TIMEOUT:		return "Execution aborted: the timeout of " + timeout.map(Duration::toMillis).orElse(0L) + " ms has been exceeded";
			case INTERRUPTED:	return "Execution aborted: the thread has been interrupted";
			default:			throw new IllegalStateException("Unsupported abort reason: " + reason);
		}
	}
}
