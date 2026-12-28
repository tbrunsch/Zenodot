package dd.kms.zenodot.v2.core.eval;

import java.time.Duration;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Notifies an {@link ExecutionBudget} when its timeout has been exceeded. All runs share one daemon thread. It is started by the
 * first run with a timeout and ends when there has been no such run for some seconds.
 */
final class Watchdog
{
	private static final ScheduledThreadPoolExecutor	EXECUTOR	= createExecutor();

	private static ScheduledThreadPoolExecutor createExecutor() {
		ScheduledThreadPoolExecutor executor = new ScheduledThreadPoolExecutor(1, runnable -> {
			Thread thread = new Thread(runnable, "Zenodot timeout");
			thread.setDaemon(true);
			return thread;
		});
		// a finished run leaves nothing behind, however long its timeout is
		executor.setRemoveOnCancelPolicy(true);
		executor.setKeepAliveTime(5, TimeUnit.SECONDS);
		executor.allowCoreThreadTimeOut(true);
		return executor;
	}

	/**
	 * Calls {@code onTimeout} after {@code timeout} unless the returned object is cancelled before
	 */
	static Future<?> schedule(Runnable onTimeout, Duration timeout) {
		return EXECUTOR.schedule(onTimeout, toNanos(timeout), TimeUnit.NANOSECONDS);
	}

	private static long toNanos(Duration duration) {
		try {
			return duration.toNanos();
		} catch (ArithmeticException e) {
			return Long.MAX_VALUE;
		}
	}
}
