package dd.kms.zenodot.documentation;

import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.access.ConstructUse;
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
import java.util.function.Supplier;
import java.util.stream.Collectors;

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
	 * Otherwise, the first script that needs a class by its name also needs the time for building the class index
	 */
	@BeforeAll
	public static void preloadClasses() {
		Parsers.preloadClasses();
	}

	/*
	 * Forbidding
	 */
	private static ParserSettingsBuilder forbidDelete() {
		return ParserSettingsBuilder.create()
			.importClasses(Channel.class)
			.accessListener(access -> {
				if (access.getConstruct().toString().contains("Channel.delete")) {
					throw new SecurityException("delete() is not allowed");
				}
			});
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"channels.get(0).delete();",
		"channels.forEach(c -> c.delete());",
		"channels.forEach(Channel::delete);",
		"try { channels.get(0).delete(); } catch (Throwable t) { }"
	})
	public void testForbiddenMember(String script) {
		EvaluationException e = assertThrows(EvaluationException.class, () -> createParser(forbidDelete()).evaluate(script));
		assertInstanceOf(SecurityException.class, e.getCause());
		assertFalse(channel.deleted);
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"Channel.class.getMethod(\"delete\").invoke(channels.get(0));",
		"new java.beans.Expression(channels.get(0), \"delete\", new Object[0]).getValue();",
		"import dd.kms.zenodot.v2.java.api.*; import dd.kms.zenodot.v2.java.api.settings.*;"
			+ " Parsers.createCodeParser(ParserSettingsBuilder.create().build()).evaluate(\"delete();\", channels.get(0));"
	})
	public void testBypass(String script) throws Exception {
		createParser(forbidDelete()).evaluate(script);
		assertTrue(channel.deleted);

		channel.deleted = false;
		EvaluationException e = assertThrows(EvaluationException.class, () -> createParser(allowList().importClasses(Channel.class)).evaluate(script));
		assertInstanceOf(SecurityException.class, e.getCause());
		assertFalse(channel.deleted);
	}

	/*
	 * Allowing
	 */
	private static ParserSettingsBuilder allowList() throws NoSuchMethodException {
		return ParserSettingsBuilder.create()
			.tag(Channel.class.getMethod("getName"), "allowed")
			.tag(Channel.class.getMethod("rename", String.class), "allowed")
			.tag(String.class.getMethod("startsWith", String.class), "allowed")
			.tag(Iterable.class.getMethod("iterator"), "allowed")
			.timeout(Duration.ofSeconds(1))
			.accessListener(access -> {
				if (!access.getTags(true).contains("allowed")) {
					throw new SecurityException(access.getConstruct() + " is not allowed");
				}
			});
	}

	@Test
	public void testAllowList() throws Exception {
		CodeParser parser = createParser(allowList());
		assertEquals(1, parser.evaluate(COUNT_SCRIPT));

		// what has happened before the denied access remains
		assertThrows(EvaluationException.class, () -> parser.evaluate(HARMFUL_SCRIPT));
		assertEquals("x", channel.getName());
		assertFalse(channel.deleted);
	}

	/**
	 * An allowed method can call others, which Zenodot does not see
	 */
	@Test
	public void testAllowedMethodCallsOthers() throws Exception {
		assertThrows(EvaluationException.class, () -> createParser(allowList()).evaluate("return \"\" + channels;"));
		CodeParser parser = createParser(allowList().tag(String.class.getMethod("valueOf", Object.class), "allowed"));
		assertEquals("[A1, B1]", parser.evaluate("return String.valueOf(channels);"));
	}

	/**
	 * A tag also applies to the methods that override the tagged one
	 */
	@Test
	public void testTagIsInherited() throws Exception {
		Variables variables = Variables.create().createVariable("task", Runnable.class, (Runnable) channel::delete, true);
		CodeParser parser = Parsers.createParserBuilder(allowList().tag(Runnable.class.getMethod("run"), "allowed").build()).variables(variables).createCodeParser();
		// the body of a lambda is still checked
		assertThrows(EvaluationException.class, () -> parser.evaluate("Runnable r = () -> System.gc(); r.run();"));
		parser.evaluate("task.run();");
		assertTrue(channel.deleted);
	}

	/*
	 * Checking in advance
	 */
	private static List<String> findForbiddenMembers(CodeParser parser, String script) throws ParseException {
		ConstructReport report = parser.getConstructs(script, null);
		if (!report.isComplete()) {
			throw new IllegalArgumentException("The script has errors: " + report.getErrors());
		}
		return report.getUses().stream()
			.filter(use -> use.getKind() != AccessKind.REFERENCE)
			.filter(use -> !parser.getTags().getEffectiveTags(use.getTags()).contains("allowed"))
			.map(ConstructUse::getConstruct)
			.map(Object::toString)
			.collect(Collectors.toList());
	}

	@Test
	public void testCheckInAdvance() throws Exception {
		CodeParser parser = createParser(allowList());
		assertEquals(new ArrayList<>(), findForbiddenMembers(parser, COUNT_SCRIPT));
		List<String> forbiddenMembers = findForbiddenMembers(parser, HARMFUL_SCRIPT);
		assertEquals(1, forbiddenMembers.size());
		assertTrue(forbiddenMembers.get(0).endsWith("Channel.delete()"), forbiddenMembers.get(0));
		assertEquals("A1", channel.getName());

		// an error could hide accesses, so such a script must be rejected
		assertThrows(IllegalArgumentException.class, () -> findForbiddenMembers(parser, "channels.foo().delete();"));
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
		CodeParser parser = createParser(allowList().timeout(Duration.ofMillis(100)));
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
		Thread.sleep(100);
		boolean stillRunning = counter.get() > count;
		// ends the thread
		counter.set(Integer.MIN_VALUE);
		assertTrue(stillRunning);
	}

	@Test
	public void testStackOverflowInApplication() throws Exception {
		CodeParser parser = createParser(allowList().tag(Channel.class.getMethod("update"), "allowed").timeout(Duration.ofSeconds(20)));
		parser.evaluate("int f(Channel c) { c.update(); try { return f(c); } catch (StackOverflowError e) { return 1; } } f(first);");
		assertEquals(channel.startedUpdates, channel.finishedUpdates + 1);
	}

	/*
	 * What comes back
	 */
	@Test
	public void testReturnedLambda() throws Exception {
		CodeParser parser = createParser(allowList().timeout(Duration.ofMillis(100)));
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
