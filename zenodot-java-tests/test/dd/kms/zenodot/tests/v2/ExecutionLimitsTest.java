package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.eval.AbortReason;
import dd.kms.zenodot.v2.core.eval.ExecutionAbortedError;
import dd.kms.zenodot.v2.java.api.*;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Timeout, step limit and cancellation by interruption (see {@link dd.kms.zenodot.v2.core.eval.ExecutionLimits})
 */
public class ExecutionLimitsTest
{
	private static final String	ENDLESS_LOOP	= "while (true) { }";

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testStepLimit(EvaluationMode mode) throws ParseException {
		ExpressionParser parser = createParser(settings(mode).stepLimit(10_000).build());
		assertEquals(45, parser.execute("int sum = 0; for (int i = 0; i < 10; i++) { sum += i; } return sum;", new TestClass()));
		String code = "int i = 0; " + ENDLESS_LOOP;
		ExecutionAbortedException e = assertThrows(ExecutionAbortedException.class, () -> parser.execute(code, new TestClass()));
		assertEquals(AbortReason.STEP_LIMIT, e.getReason());
		assertTrue(e.getPosition() >= code.indexOf("while"), "The abort must be reported inside the loop, but was reported at " + e.getPosition());
		assertInstanceOf(ExecutionAbortedError.class, e.getCause());
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testTimeout(EvaluationMode mode) {
		ExpressionParser parser = createParser(settings(mode).timeout(Duration.ofMillis(50)).build());
		long start = System.nanoTime();
		ExecutionAbortedException e = assertThrows(ExecutionAbortedException.class, () -> parser.execute(ENDLESS_LOOP, new TestClass()));
		assertEquals(AbortReason.TIMEOUT, e.getReason());
		assertTrue(Duration.ofNanos(System.nanoTime() - start).compareTo(Duration.ofSeconds(5)) < 0, "The timeout fired too late");
	}

	@Test
	public void testInterruptedThreadAbortsImmediately() {
		ExpressionParser parser = createParser(settings(EvaluationMode.MIXED).build());
		Thread.currentThread().interrupt();
		try {
			ExecutionAbortedException e = assertThrows(ExecutionAbortedException.class, () -> parser.execute(ENDLESS_LOOP, new TestClass()));
			assertEquals(AbortReason.INTERRUPTED, e.getReason());
			assertTrue(Thread.currentThread().isInterrupted(), "The interrupt flag must stay set");
		} finally {
			Thread.interrupted();
		}
	}

	/**
	 * The script catches the {@link InterruptedException} of {@code Thread.sleep()}, which clears the interrupt flag,
	 * and continues. The cancellation must still abort the run.
	 */
	@Test
	public void testCancellationCannotBeIgnoredByCatchingInterruptedException() throws InterruptedException {
		ExpressionParser parser = createParser(settings(EvaluationMode.MIXED).build());
		String code = "while (true) { try { Thread.sleep(10000); } catch (Throwable t) { } }";
		AtomicReference<Throwable> thrown = new AtomicReference<>();
		Thread thread = new Thread(() -> {
			try {
				parser.execute(code, new TestClass());
			} catch (Throwable t) {
				thrown.set(t);
			}
		});
		thread.start();
		Thread.sleep(200);
		thread.interrupt();
		thread.join(5000);
		assertFalse(thread.isAlive(), "The script has not been aborted");
		ExecutionAbortedException e = assertInstanceOf(ExecutionAbortedException.class, thrown.get());
		assertEquals(AbortReason.INTERRUPTED, e.getReason());
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testScriptCannotCatchAbort(EvaluationMode mode) {
		ExpressionParser parser = createParser(settings(mode).stepLimit(10_000).build());
		String code = "int caught = 0; while (true) { try { " + ENDLESS_LOOP + " } catch (Throwable t) { caught++; } }";
		ExecutionAbortedException e = assertThrows(ExecutionAbortedException.class, () -> parser.execute(code, new TestClass()));
		assertEquals(AbortReason.STEP_LIMIT, e.getReason());
	}

	/**
	 * The abort happens in a lambda that {@code ArrayList.forEach()} calls. It must pass through the Java code and
	 * the {@code catch} of the script.
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testAbortInLambdaCalledByJavaCode(EvaluationMode mode) {
		ExpressionParser parser = createParser(settings(mode).stepLimit(10_000).build());
		String code = "try { names.forEach((Object o) -> { " + ENDLESS_LOOP + " }); } catch (Throwable t) { } return 1;";
		ExecutionAbortedException e = assertThrows(ExecutionAbortedException.class, () -> parser.execute(code, new TestClass()));
		assertEquals(AbortReason.STEP_LIMIT, e.getReason());
		int loopStart = code.indexOf(ENDLESS_LOOP);
		assertTrue(loopStart <= e.getPosition() && e.getPosition() < loopStart + ENDLESS_LOOP.length(), "The abort must be reported inside the lambda, but was reported at " + e.getPosition());
	}

	/**
	 * Under dynamic typing, code completion executes the code before the caret
	 */
	@Test
	public void testCompletionUnderDynamicTyping() {
		ExpressionParser parser = createParser(settings(EvaluationMode.DYNAMIC_TYPING).stepLimit(10_000).build());
		String code = ENDLESS_LOOP + " names.isEm";
		ExecutionAbortedException e = assertThrows(ExecutionAbortedException.class, () -> parser.getCodeCompletions(code, code.length(), new TestClass()));
		assertEquals(AbortReason.STEP_LIMIT, e.getReason());
	}

	/**
	 * Each call of a lambda after its run gets its own budget: 100 calls together take more steps than the limit,
	 * but each call stays below it.
	 */
	@Test
	@SuppressWarnings("unchecked")
	public void testLambdaParserLambdaGetsBudgetPerCall() throws ParseException {
		ParserSettings settings = settings(EvaluationMode.MIXED).stepLimit(1_000).build();
		Predicate<String> finite = Parsers.createExpressionParserBuilder(settings).createLambdaParser(Predicate.class)
			.evaluate("s -> { int i = 0; while (i < 10) { i++; } return true; }", null);
		for (int i = 0; i < 100; i++) {
			assertTrue(finite.test("x"));
		}
		Predicate<String> endless = Parsers.createExpressionParserBuilder(settings).createLambdaParser(Predicate.class)
			.evaluate("s -> { " + ENDLESS_LOOP + " }", null);
		ExecutionAbortedError e = assertThrows(ExecutionAbortedError.class, () -> endless.test("x"));
		assertEquals(AbortReason.STEP_LIMIT, e.getReason());
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testScriptLambdaCalledAfterRun(EvaluationMode mode) throws ParseException {
		ExpressionParser parser = createParser(settings(mode).stepLimit(10_000).build());
		Runnable runnable = (Runnable) parser.execute("Runnable r = () -> { " + ENDLESS_LOOP + " }; return r;", new TestClass());
		ExecutionAbortedError e = assertThrows(ExecutionAbortedError.class, runnable::run);
		assertEquals(AbortReason.STEP_LIMIT, e.getReason());
	}

	@Test
	public void testNoLimitsByDefault() throws ParseException {
		ExpressionParser parser = createParser(settings(EvaluationMode.MIXED).build());
		assertEquals(100_000, parser.execute("int i = 0; while (i < 100000) { i++; } return i;", new TestClass()));
	}

	private static ParserSettingsBuilder settings(EvaluationMode mode) {
		return ParserSettingsBuilder.create().evaluationMode(mode);
	}

	private static ExpressionParser createParser(ParserSettings settings) {
		return Parsers.createExpressionParser(settings);
	}

	public static class TestClass
	{
		public final List<String>	names	= new ArrayList<>(Arrays.asList("a", "b", "c"));
	}
}
