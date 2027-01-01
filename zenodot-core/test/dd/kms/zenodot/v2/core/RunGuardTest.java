package dd.kms.zenodot.v2.core;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.eval.AbortReason;
import dd.kms.zenodot.v2.core.eval.ExecutionAbortedError;
import dd.kms.zenodot.v2.core.eval.RunGuard;
import dd.kms.zenodot.v2.core.nodes.ErrorNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The watchdog interrupts the thread of a run when the timeout has been exceeded, but never after the run
 */
class RunGuardTest
{
	private static final String	TEXT	= "";
	private static final Node	NODE	= new ErrorNode(0, 0, "");

	/**
	 * The called code swallows the interrupt, but the next step ends the run
	 */
	@Test
	void testBlockingCode() {
		run(Duration.ofMillis(50), guard -> {
			assertThrows(InterruptedException.class, () -> Thread.sleep(10_000));
			assertEquals(AbortReason.TIMEOUT, assertThrows(ExecutionAbortedError.class, () -> guard.step(TEXT, NODE)).getReason());
			return assertThrows(ExecutionAbortedError.class, () -> guard.checkTimeout(TEXT, NODE));
		});
	}

	@Test
	void testInterruptFlagIsClearedAtEnd() {
		ExecutionAbortedError error = assertThrows(ExecutionAbortedError.class, () -> run(Duration.ofMillis(50), guard -> stepFor(guard, Duration.ofSeconds(10))));
		assertEquals(AbortReason.TIMEOUT, error.getReason());
		assertFalse(Thread.interrupted());
	}

	/**
	 * Only the interrupt of the watchdog is cleared
	 */
	@Test
	void testInterruptOfHost() {
		Thread.currentThread().interrupt();
		ExecutionAbortedError error = assertThrows(ExecutionAbortedError.class, () -> run(Duration.ofSeconds(10), guard -> stepFor(guard, Duration.ofSeconds(1))));
		assertTrue(Thread.interrupted());
		assertEquals(AbortReason.INTERRUPTED, error.getReason());
	}

	/**
	 * The pause is longer than the timeout. The time before and after the pause counts together.
	 */
	@Test
	void testPause() {
		long[] activeTime = new long[1];
		run(Duration.ofMillis(300), guard -> {
			stepFor(guard, Duration.ofMillis(100));
			String answer = guard.pauseTimeout(TEXT, NODE, g -> {
				sleep(600);
				return "answer";
			});
			assertEquals("answer", answer);
			long start = System.nanoTime();
			assertEquals(AbortReason.TIMEOUT, assertThrows(ExecutionAbortedError.class, () -> stepFor(guard, Duration.ofSeconds(10))).getReason());
			activeTime[0] = Duration.ofNanos(System.nanoTime() - start).toMillis();
			// no pause after the timeout
			assertThrows(ExecutionAbortedError.class, () -> guard.pauseTimeout(TEXT, NODE, g -> fail()));
			return null;
		});
		// 200 ms are left
		assertTrue(activeTime[0] >= 100 && activeTime[0] < 290, () -> activeTime[0] + " ms");
		assertFalse(Thread.interrupted());
	}

	/**
	 * The time stands still until the last thread has ended its pause
	 */
	@Test
	void testPausesOfSeveralThreads() throws Exception {
		run(Duration.ofMillis(200), guard -> {
			Thread thread = new Thread(() -> guard.pauseTimeout(TEXT, NODE, g -> sleep(800)));
			guard.pauseTimeout(TEXT, NODE, g -> {
				thread.start();
				return sleep(300);
			});
			// longer than the timeout, but the other thread is still waiting
			stepFor(guard, Duration.ofMillis(350));
			thread.join();
			return assertThrows(ExecutionAbortedError.class, () -> stepFor(guard, Duration.ofSeconds(10)));
		});
	}

	/**
	 * Pauses that start and end at about the time of the timeout: the code in the pause is never interrupted
	 */
	@Test
	void testPauseAtTimeout() {
		Random random = new Random(1);
		long end = System.nanoTime() + Duration.ofSeconds(1).toNanos();
		int numAborted = 0;
		while (System.nanoTime() < end) {
			try {
				run(Duration.ofNanos(100_000), guard -> {
					while (true) {
						stepFor(guard, Duration.ofNanos(random.nextInt(50_000)));
						guard.pauseTimeout(TEXT, NODE, g -> {
							long pauseEnd = System.nanoTime() + random.nextInt(50_000);
							while (System.nanoTime() < pauseEnd) {
								assertFalse(Thread.currentThread().isInterrupted());
							}
							return null;
						});
					}
				});
			} catch (ExecutionAbortedError e) {
				numAborted++;
				assertEquals(AbortReason.TIMEOUT, e.getReason());
			}
			assertFalse(Thread.interrupted());
		}
		assertTrue(numAborted > 0);
	}

	@Nullable
	private static Object sleep(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			fail(e);
		}
		return null;
	}

	/**
	 * The run ends with a result as well as with an exception
	 */
	@Test
	void testNoInterruptAfterEnd() throws InterruptedException {
		RunGuard finished = run(Duration.ofMillis(50), guard -> {
			assertFalse(guard.isFinished());
			return guard;
		});
		assertTrue(finished.isFinished());
		assertThrows(IOException.class, () -> run(Duration.ofMillis(50), guard -> {
			throw new IOException();
		}));
		Thread.sleep(150);
	}

	/**
	 * Runs that end at about the time of their timeout. It is random what comes first, but the interrupt must neither be taken for
	 * one of the host nor reach the code after the run.
	 */
	@Test
	void testEndAtTimeout() throws InterruptedException {
		AtomicInteger numAborted = new AtomicInteger();
		AtomicInteger numWrongReasons = new AtomicInteger();
		AtomicInteger numInterruptsAfterEnd = new AtomicInteger();
		long end = System.nanoTime() + Duration.ofSeconds(2).toNanos();
		List<Thread> threads = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			Thread thread = new Thread(() -> {
				Random random = new Random();
				while (System.nanoTime() < end) {
					try {
						run(Duration.ofNanos(100_000), guard -> stepFor(guard, Duration.ofNanos(random.nextInt(3_000_000))));
					} catch (ExecutionAbortedError e) {
						numAborted.incrementAndGet();
						if (e.getReason() != AbortReason.TIMEOUT) {
							numWrongReasons.incrementAndGet();
						}
					}
					if (Thread.interrupted()) {
						numInterruptsAfterEnd.incrementAndGet();
					}
				}
			});
			thread.start();
			threads.add(thread);
		}
		for (Thread thread : threads) {
			thread.join();
		}
		assertTrue(numAborted.get() > 0);
		assertEquals(0, numWrongReasons.get(), numAborted + " aborted");
		assertEquals(0, numInterruptsAfterEnd.get(), numAborted + " aborted");
	}

	private static <T, E extends Throwable> T run(Duration timeout, RunGuard.Body<T, E> body) throws E {
		return RunGuard.run(Optional.of(timeout), body);
	}

	@Nullable
	private static Object stepFor(RunGuard guard, Duration duration) {
		long end = System.nanoTime() + duration.toNanos();
		while (System.nanoTime() < end) {
			guard.step(TEXT, NODE);
		}
		return null;
	}
}
