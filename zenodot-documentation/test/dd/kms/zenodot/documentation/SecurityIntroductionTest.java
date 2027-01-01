package dd.kms.zenodot.documentation;

import dd.kms.zenodot.v2.core.access.Access;
import dd.kms.zenodot.v2.core.eval.ExecutionAbortedError;
import dd.kms.zenodot.v2.core.eval.RunGuard;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExecutionAbortedException;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.result.ConstructReport;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.types.JavaTypes;
import dd.kms.zenodot.v2.tagfiles.JavaTagFile;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The examples of {@code docs/IntroductionSecurity.md}: scripts that try to delete channels or to block the application
 */
public class SecurityIntroductionTest
{
	private static final String	COUNT_SCRIPT	= String.join("\n",
		"int count = 0;",
		"for (var channel : channels) {",
		"    if (channel.getName().startsWith(\"A\")) { count++; }",
		"}",
		"return count;");

	private static final String	HARMFUL_SCRIPT	= String.join("\n",
		"for (var channel : channels) {",
		"    channel.rename(\"x\");",
		"    channel.delete();",
		"}");

	private final Channel		channel			= new Channel("A1");
	private final List<Channel>	channels		= new ArrayList<>(Arrays.asList(channel, new Channel("B1")));

	/**
	 * Otherwise, the first script that needs a class by its name also needs the time for building the class index. The same holds for the
	 * classes of Zenodot, so the first script gets more time.
	 */
	@BeforeAll
	public static void warmUp() throws Exception {
		Parsers.preloadClasses();
		new SecurityIntroductionTest().createParser(createSettings(access -> true).timeout(Duration.ofSeconds(20))).evaluate(COUNT_SCRIPT);
	}

	/*
	 * Asking the user
	 */
	private static ParserSettingsBuilder createSettings(Predicate<Access> askUser) throws NoSuchMethodException {
		return ParserSettingsBuilder.create()
			.extension(JavaTagFile.jdk())
			.extension(JavaTagFile.zenodot())
			.tag(Channel.class.getMethod("delete"), "deletion")
			.tagRelation("deletion", "security")
			.timeout(Duration.ofSeconds(1))
			.accessListener(access -> {
				if (access.getTags(true).contains("security") && !askUser.test(access)) {
					throw new SecurityException("The user has refused the access");
				}
			});
	}

	/**
	 * The user is only asked before {@code delete()}. What has happened before remains.
	 */
	@Test
	public void testQuestion() throws Exception {
		List<String> questions = new ArrayList<>();
		CodeParser parser = createParser(createSettings(access -> !questions.add(access.getConstruct().toString())));
		assertEquals(1, parser.evaluate(COUNT_SCRIPT));
		assertEquals(0, questions.size());

		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate(HARMFUL_SCRIPT));
		assertInstanceOf(SecurityException.class, e.getCause());
		assertEquals(1, questions.size());
		assertTrue(questions.get(0).endsWith("Channel.delete()"), questions.get(0));
		assertEquals("x", channel.getName());
		assertFalse(channel.deleted);

		// the user agrees
		createParser(createSettings(access -> true)).evaluate(HARMFUL_SCRIPT);
		assertTrue(channel.deleted);
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"channels.get(0).delete();",
		"channels.forEach(c -> c.delete());",
		"channels.forEach(Channel::delete);",
		"try { channels.get(0).delete(); } catch (Throwable t) { }",
		"Channel.class.getMethod(\"delete\").invoke(channels.get(0));",
		"new java.beans.Expression(channels.get(0), \"delete\", new Object[0]).getValue();",
		"import dd.kms.zenodot.v2.java.api.*; import dd.kms.zenodot.v2.java.api.settings.*;"
			+ " Parsers.createCodeParser(ParserSettingsBuilder.create().build()).evaluate(\"delete();\", channels.get(0));"
	})
	public void testWaysAroundTheQuestion(String script) throws Exception {
		CodeParser parser = createParser(createSettings(access -> false));
		assertTrue(needsAttention(parser, script));
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate(script));
		assertInstanceOf(SecurityException.class, e.getCause());
		assertFalse(channel.deleted);
	}

	/**
	 * Zenodot does not see what a method without a tag calls
	 */
	@Test
	public void testUntaggedMethodCallsOthers() throws Exception {
		Variables variables = Variables.create().createVariable("task", Runnable.class, (Runnable) channel::delete, true);
		CodeParser parser = Parsers.createParserBuilder(createSettings(access -> false).build()).variables(variables).createCodeParser();
		// the body of a lambda is checked
		assertThrows(EvaluationException.class, () -> parser.evaluate("Runnable r = () -> System.exit(0); r.run();"));
		parser.evaluate("task.run();");
		assertTrue(channel.deleted);
	}

	/*
	 * Checking in advance
	 */
	private static boolean needsAttention(CodeParser parser, String script) {
		ConstructReport report = parser.getConstructs(script);
		return !report.isComplete() || report.getTags().contains("security");
	}

	@Test
	public void testCheckInAdvance() throws Exception {
		CodeParser parser = createParser(createSettings(access -> false));
		assertFalse(needsAttention(parser, COUNT_SCRIPT));
		assertTrue(needsAttention(parser, HARMFUL_SCRIPT));
		assertEquals("A1", channel.getName());

		// an error could hide accesses
		assertTrue(needsAttention(parser, "channels.foo().delete();"));
	}

	/*
	 * Resources
	 */
	@ParameterizedTest
	@ValueSource(strings = {
		"while (true) { }",
		"while (true) { try { while (true) { } } catch (Throwable t) { } finally { while (true) { } } }"
	})
	public void testTimeout(String script) throws Exception {
		CodeParser parser = createParser(createSettings(access -> true).timeout(Duration.ofMillis(100)));
		assertThrows(ExecutionAbortedException.class, () -> parser.evaluate(script));
	}

	@Test
	public void testMemoryNeedsNoAccess() throws ParseException {
		CodeParser parser = createParser(ParserSettingsBuilder.create().accessListener(access -> { throw new SecurityException(); }));
		assertEquals(3, parser.evaluate("Object[] all = null; int i = 0; for (; i < 3; i++) { all = new Object[]{ all, new long[1000] }; } return i;"));
	}

	@Test
	public void testThreadOutlivesTimeout() throws Exception {
		AtomicInteger counter = new AtomicInteger();
		Variables variables = Variables.create().createVariable("counter", counter, true);
		CodeParser parser = Parsers.createParserBuilder(ParserSettingsBuilder.create().timeout(Duration.ofMillis(100)).build()).variables(variables).createCodeParser();
		parser.evaluate("new Thread(() -> { while (counter.get() >= 0) { counter.incrementAndGet(); } }).start();");
		Thread.sleep(300);
		int count = counter.get();
		// on a busy computer, the thread can need some time for the next step
		long end = System.nanoTime() + Duration.ofSeconds(10).toNanos();
		while (counter.get() == count && System.nanoTime() < end) {
			Thread.sleep(10);
		}
		boolean stillRunning = counter.get() > count;
		// ends the thread
		counter.set(Integer.MIN_VALUE);
		assertTrue(stillRunning);
	}

	@Test
	public void testStackOverflowInApplication() throws Exception {
		CodeParser parser = createParser(createSettings(access -> true).timeout(Duration.ofSeconds(20)));
		parser.evaluate("int f(Channel c) { c.update(); try { return f(c); } catch (StackOverflowError e) { return 1; } } f(first);");
		assertEquals(channel.startedUpdates, channel.finishedUpdates + 1);
	}

	/*
	 * What comes back
	 */
	@Test
	public void testReturnedLambda() throws Exception {
		CodeParser parser = createParser(createSettings(access -> false).timeout(Duration.ofSeconds(20)));
		Supplier<?> delete = (Supplier<?>) parser.evaluate("java.util.function.Supplier<Integer> s = () -> { first.delete(); return 1; }; return s;");
		assertThrows(RuntimeException.class, delete::get);
		assertFalse(channel.deleted);

		Supplier<?> loop = (Supplier<?>) parser.evaluate("java.util.function.Supplier<Integer> s = () -> { while (true) { } }; return s;");
		assertThrows(ExecutionAbortedError.class, () -> RunGuard.run(Optional.of(Duration.ofMillis(100)), guard -> loop.get()));
	}

	@Test
	public void testReturnedObject() throws ParseException {
		Object result = createParser(ParserSettingsBuilder.create()).evaluate("import java.util.*; List<Object> a = new ArrayList<>(); List<Object> b = new ArrayList<>(); a.add(b); b.add(a); return a;");
		assertThrows(StackOverflowError.class, result::toString);
	}

	@Test
	public void testVariables() throws ParseException {
		Variables variables = Variables.create().createVariable("limit", 10, false).createVariable("maximum", 20, true);
		CodeParser parser = Parsers.createParserBuilder(ParserSettingsBuilder.create().build()).variables(variables).createCodeParser();
		parser.evaluate("limit = 1000;");
		assertEquals(1000, variables.getValue("limit"));
		assertThrows(SemanticException.class, () -> parser.evaluate("maximum = 1000;"));
	}

	private CodeParser createParser(ParserSettingsBuilder settings) {
		Variables variables = Variables.create()
			.createVariable("channels", JavaTypes.parameterized(List.class, Channel.class), channels, true)
			.createVariable("first", channel, true);
		return Parsers.createParserBuilder(settings.importClasses(Channel.class).build()).variables(variables).createCodeParser();
	}

	public static class Channel
	{
		private String	name;
		private boolean	deleted;
		private int		startedUpdates;
		private int		finishedUpdates;

		Channel(String name) {
			this.name = name;
		}

		public String getName() {
			return name;
		}

		public void rename(String name) {
			this.name = name;
		}

		public void delete() {
			deleted = true;
		}

		/**
		 * Needs more stack than a call in a script, so that the stack overflow happens here
		 */
		public void update() {
			startedUpdates++;
			useStack(1000);
			finishedUpdates++;
		}

		private static int useStack(int depth) {
			return depth == 0 ? 0 : 1 + useStack(depth - 1);
		}

		@Override
		public String toString() {
			return name;
		}
	}
}
