package dd.kms.zenodot.v2.core;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.eval.AbortReason;
import dd.kms.zenodot.v2.core.eval.ExecutionAbortedError;
import dd.kms.zenodot.v2.core.eval.ExecutionBudget;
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
class ExecutionBudgetTest
{
	private static final String	TEXT	= "";
	private static final Node	NODE	= new ErrorNode(0, 0, "");

	/**
	 * The called code swallows the interrupt, but the next step ends the run
	 */
	@Test
	void testBlockingCode() {
		run(Duration.ofMillis(50), budget -> {
			assertThrows(InterruptedException.class, () -> Thread.sleep(10_000));
			assertEquals(AbortReason.TIMEOUT, assertThrows(ExecutionAbortedError.class, () -> budget.step(TEXT, NODE)).getReason());
			return assertThrows(ExecutionAbortedError.class, () -> budget.checkTimeout(TEXT, NODE));
		});
	}

	@Test
	void testInterruptFlagIsClearedAtEnd() {
		ExecutionAbortedError error = assertThrows(ExecutionAbortedError.class, () -> run(Duration.ofMillis(50), budget -> stepFor(budget, Duration.ofSeconds(10))));
		assertEquals(AbortReason.TIMEOUT, error.getReason());
		assertFalse(Thread.interrupted());
	}

	/**
	 * Only the interrupt of the watchdog is cleared
	 */
	@Test
	void testInterruptOfHost() {
		Thread.currentThread().interrupt();
		ExecutionAbortedError error = assertThrows(ExecutionAbortedError.class, () -> run(Duration.ofSeconds(10), budget -> stepFor(budget, Duration.ofSeconds(1))));
		assertTrue(Thread.interrupted());
		assertEquals(AbortReason.INTERRUPTED, error.getReason());
	}

	/**
	 * The run ends with a result as well as with an exception
	 */
	@Test
	void testNoInterruptAfterEnd() throws InterruptedException {
		ExecutionBudget finished = run(Duration.ofMillis(50), budget -> {
			assertFalse(budget.isFinished());
			return budget;
		});
		assertTrue(finished.isFinished());
		assertThrows(IOException.class, () -> run(Duration.ofMillis(50), budget -> {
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
						run(Duration.ofNanos(100_000), budget -> stepFor(budget, Duration.ofNanos(random.nextInt(3_000_000))));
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

	private static <T, E extends Throwable> T run(Duration timeout, ExecutionBudget.Body<T, E> body) throws E {
		return ExecutionBudget.run(Optional.of(timeout), body);
	}

	@Nullable
	private static Object stepFor(ExecutionBudget budget, Duration duration) {
		long end = System.nanoTime() + duration.toNanos();
		while (System.nanoTime() < end) {
			budget.step(TEXT, NODE);
		}
		return null;
	}
}
