package dd.kms.zenodot.v2.core;

import dd.kms.zenodot.v2.core.eval.AbortReason;
import dd.kms.zenodot.v2.core.eval.ExecutionAbortedError;
import dd.kms.zenodot.v2.core.eval.ExecutionBudget;
import dd.kms.zenodot.v2.core.nodes.ErrorNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import org.junit.jupiter.api.Test;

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
		ExecutionBudget budget = start(Duration.ofMillis(50));
		try {
			assertThrows(InterruptedException.class, () -> Thread.sleep(10_000));
			assertEquals(AbortReason.TIMEOUT, assertThrows(ExecutionAbortedError.class, () -> budget.step(TEXT, NODE)).getReason());
			assertThrows(ExecutionAbortedError.class, () -> budget.checkTimeout(TEXT, NODE));
		} finally {
			budget.finish();
		}
	}

	@Test
	void testInterruptFlagIsClearedAtEnd() {
		ExecutionBudget budget = start(Duration.ofMillis(50));
		ExecutionAbortedError error = assertThrows(ExecutionAbortedError.class, () -> stepFor(budget, Duration.ofSeconds(10)));
		assertEquals(AbortReason.TIMEOUT, error.getReason());
		budget.finish();
		assertFalse(Thread.interrupted());
	}

	/**
	 * Only the interrupt of the watchdog is cleared
	 */
	@Test
	void testInterruptOfHost() {
		ExecutionBudget budget = start(Duration.ofSeconds(10));
		Thread.currentThread().interrupt();
		assertEquals(AbortReason.INTERRUPTED, assertThrows(ExecutionAbortedError.class, () -> budget.step(TEXT, NODE)).getReason());
		budget.finish();
		assertTrue(Thread.interrupted());
	}

	@Test
	void testNoInterruptAfterEnd() throws InterruptedException {
		start(Duration.ofMillis(50)).finish();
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
					ExecutionBudget budget = start(Duration.ofNanos(100_000));
					try {
						stepFor(budget, Duration.ofNanos(random.nextInt(3_000_000)));
					} catch (ExecutionAbortedError e) {
						numAborted.incrementAndGet();
						if (e.getReason() != AbortReason.TIMEOUT) {
							numWrongReasons.incrementAndGet();
						}
					} finally {
						budget.finish();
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

	private static ExecutionBudget start(Duration timeout) {
		return ExecutionBudget.start(Optional.of(timeout));
	}

	private static void stepFor(ExecutionBudget budget, Duration duration) {
		long end = System.nanoTime() + duration.toNanos();
		while (System.nanoTime() < end) {
			budget.step(TEXT, NODE);
		}
	}
}
