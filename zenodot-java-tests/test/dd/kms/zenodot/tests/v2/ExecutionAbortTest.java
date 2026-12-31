package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.eval.AbortReason;
import dd.kms.zenodot.v2.core.eval.ExecutionAbortedError;
import dd.kms.zenodot.v2.core.eval.RunGuard;
import dd.kms.zenodot.v2.java.api.*;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Timeout and cancellation by interruption (see {@link dd.kms.zenodot.v2.core.eval.RunGuard})
 */
public class ExecutionAbortTest
{
	private static final String		ENDLESS_LOOP	= "while (true) { }";
	private static final Duration	TIMEOUT			= Duration.ofMillis(500);

	/**
	 * Otherwise, the first run would need its time for the class index
	 */
	@BeforeAll
	public static void preloadClasses() {
		Parsers.preloadClasses();
	}

	@Test
	public void testPosition() {
		CodeParser parser = createParser(ParserSettingsBuilder.create().timeout(TIMEOUT).build());
		String code = "int i = 0; " + ENDLESS_LOOP;
		ExecutionAbortedException e = assertThrows(ExecutionAbortedException.class, () -> parser.evaluate(code, new TestClass()));
		assertEquals(AbortReason.TIMEOUT, e.getReason());
		assertTrue(e.getPosition() >= code.indexOf("while"), "The abort must be reported inside the loop, but was reported at " + e.getPosition());
		assertInstanceOf(ExecutionAbortedError.class, e.getCause());
	}

	@Test
	public void testTimeout() {
		CodeParser parser = createParser(ParserSettingsBuilder.create().timeout(TIMEOUT).build());
		long start = System.nanoTime();
		ExecutionAbortedException e = assertThrows(ExecutionAbortedException.class, () -> parser.evaluate(ENDLESS_LOOP, new TestClass()));
		assertEquals(AbortReason.TIMEOUT, e.getReason());
		assertTrue(Duration.ofNanos(System.nanoTime() - start).compareTo(Duration.ofSeconds(5)) < 0, "The timeout fired too late");
	}

	/**
	 * For each unclosed bracket, the parser looks for the closing one, so it would need about a minute for this text
	 */
	@Test
	public void testTimeoutOfParser() {
		CodeParser parser = createParser(ParserSettingsBuilder.create().timeout(TIMEOUT).build());
		String statement = String.join("", Collections.nCopies(200, "a::b(")) + "; ";
		String code = String.join("", Collections.nCopies(400, statement));
		assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
			ExecutionAbortedException e = assertThrows(ExecutionAbortedException.class, () -> parser.evaluate(code, null));
			assertEquals(AbortReason.TIMEOUT, e.getReason());
			assertThrows(ExecutionAbortedException.class, () -> parser.compile(code, null));
			assertThrows(ExecutionAbortedException.class, () -> parser.getCompletions(code, code.length(), null));
			assertThrows(ExecutionAbortedError.class, () -> parser.getConstructs(code, null));
			// the abort does not affect later runs
			assertEquals(1, parser.evaluate("return 1;", null));
		});
	}

	/**
	 * The watchdog ends called code that blocks, even if the code swallows the interrupt
	 */
	@Test
	public void testTimeoutInBlockingCode() throws ParseException {
		CodeParser parser = createParser(ParserSettingsBuilder.create().timeout(TIMEOUT).build());
		for (String code : new String[]{ "Thread.sleep(60000);", "try { Thread.sleep(60000); } catch (InterruptedException e) { } return 1;", "return block();", "return \"\" + blocking;" }) {
			ExecutionAbortedException e = assertThrows(ExecutionAbortedException.class, () -> parser.evaluate(code, new TestClass()), code);
			assertEquals(AbortReason.TIMEOUT, e.getReason(), code);
			assertFalse(Thread.interrupted(), code);
		}
	}

	/**
	 * No kind of run may leave a timeout behind that interrupts the host later
	 */
	@Test
	public void testNoInterruptAfterRun() throws ParseException, InterruptedException {
		ParserSettings settings = ParserSettingsBuilder.create().timeout(Duration.ofSeconds(2)).build();
		CodeParser parser = createParser(settings);
		TestClass testClass = new TestClass();
		assertEquals(3, parser.evaluate("return names.size();", testClass));
		assertEquals(3, parser.compile("return names.size();", testClass).evaluate(testClass));
		assertFalse(parser.getCompletions("names.", 6, testClass).isEmpty());
		parser.getExecutableArgumentInfo("names.get(", 10, testClass);
		parser.getConstructs("names.size();", testClass);
		assertThrows(SemanticException.class, () -> parser.evaluate("unknown();", testClass));
		ClassParser classParser = Parsers.createClassParser(settings);
		PackageParser packageParser = Parsers.createPackageParser(settings);
		classParser.evaluate("java.lang.String");
		classParser.getCompletions("java.lang.Strin", 15);
		packageParser.evaluate("java.lang");
		packageParser.getCompletions("java.lan", 8);
		assertThrows(ParseException.class, () -> classParser.evaluate("java.lang.Unknown"));
		Thread.sleep(2500);
	}

	@Test
	public void testInterruptedThreadAbortsImmediately() {
		CodeParser parser = createParser(ParserSettingsBuilder.create().build());
		Thread.currentThread().interrupt();
		try {
			ExecutionAbortedException e = assertThrows(ExecutionAbortedException.class, () -> parser.evaluate(ENDLESS_LOOP, new TestClass()));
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
		CodeParser parser = createParser(ParserSettingsBuilder.create().build());
		String code = "while (true) { try { Thread.sleep(10000); } catch (Throwable t) { } }";
		AtomicReference<Throwable> thrown = new AtomicReference<>();
		Thread thread = new Thread(() -> {
			try {
				parser.evaluate(code, new TestClass());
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

	@Test
	public void testScriptCannotCatchAbort() {
		CodeParser parser = createParser(ParserSettingsBuilder.create().timeout(TIMEOUT).build());
		String code = "int caught = 0; while (true) { try { " + ENDLESS_LOOP + " } catch (Throwable t) { caught++; } }";
		ExecutionAbortedException e = assertThrows(ExecutionAbortedException.class, () -> parser.evaluate(code, new TestClass()));
		assertEquals(AbortReason.TIMEOUT, e.getReason());
	}

	/**
	 * The abort happens in a lambda that {@code ArrayList.forEach()} calls. It must pass through the Java code and
	 * the {@code catch} of the script.
	 */
	@Test
	public void testAbortInLambdaCalledByJavaCode() {
		CodeParser parser = createParser(ParserSettingsBuilder.create().timeout(TIMEOUT).build());
		String code = "try { names.forEach((Object o) -> { " + ENDLESS_LOOP + " }); } catch (Throwable t) { } return 1;";
		ExecutionAbortedException e = assertThrows(ExecutionAbortedException.class, () -> parser.evaluate(code, new TestClass()));
		assertEquals(AbortReason.TIMEOUT, e.getReason());
		int loopStart = code.indexOf(ENDLESS_LOOP);
		assertTrue(loopStart <= e.getPosition() && e.getPosition() < loopStart + ENDLESS_LOOP.length(), "The abort must be reported inside the lambda, but was reported at " + e.getPosition());
	}

	/**
	 * Under dynamic typing, the completion of an expression executes the text before the caret
	 */
	@Test
	public void testCompletionUnderDynamicTyping() {
		ExpressionParser parser = Parsers.createExpressionParser(ParserSettingsBuilder.create().evaluationMode(EvaluationMode.DYNAMIC_TYPING).timeout(TIMEOUT).build());
		String expression = "switch (1) { default -> { " + ENDLESS_LOOP + " names.isEm";
		ExecutionAbortedException e = assertThrows(ExecutionAbortedException.class, () -> parser.getCompletions(expression, expression.length(), new TestClass()));
		assertEquals(AbortReason.TIMEOUT, e.getReason());
	}

	/**
	 * The timeout limits the script, but not what the script returns
	 */
	@Test
	public void testNoTimeoutAfterRun() throws ParseException {
		ParserSettings settings = ParserSettingsBuilder.create().timeout(TIMEOUT).build();
		String lambda = "s -> { Thread.sleep(" + 2 * TIMEOUT.toMillis() + "); return true; }";
		Predicate<String> predicate = Parsers.createParserBuilder(settings).createLambdaParser(Predicate.class).evaluate(lambda, null);
		assertTrue(predicate.test("x"));
		predicate = (Predicate<String>) createParser(settings).evaluate("java.util.function.Predicate<String> p = " + lambda + "; return p;", null);
		assertTrue(predicate.test("x"));
	}

	/**
	 * A host can limit the calls of a lambda after its run. For the lambda, this is an interruption by the host.
	 */
	@Test
	public void testHostLimitsLambda() throws ParseException {
		CodeParser parser = createParser(ParserSettingsBuilder.create().build());
		Runnable runnable = (Runnable) parser.evaluate("Runnable r = () -> { " + ENDLESS_LOOP + " }; return r;", new TestClass());
		ExecutionAbortedError e = assertThrows(ExecutionAbortedError.class, () -> RunGuard.run(Optional.of(TIMEOUT), guard -> {
			runnable.run();
			return null;
		}));
		assertEquals(AbortReason.INTERRUPTED, e.getReason());
		assertFalse(Thread.interrupted());
	}

	@Test
	public void testNoTimeoutByDefault() throws ParseException {
		CodeParser parser = createParser(ParserSettingsBuilder.create().build());
		assertEquals(100_000, parser.evaluate("int i = 0; while (i < 100000) { i++; } return i;", new TestClass()));
	}

	private static CodeParser createParser(ParserSettings settings) {
		return Parsers.createCodeParser(settings);
	}

	public static class TestClass
	{
		public final List<String>	names		= new ArrayList<>(Arrays.asList("a", "b", "c"));
		public final Object			blocking	= new Object() {
			@Override
			public String toString() {
				return block();
			}
		};

		public String block() {
			try {
				Thread.sleep(60_000);
				return "finished";
			} catch (InterruptedException e) {
				return "interrupted";
			}
		}
	}
}
