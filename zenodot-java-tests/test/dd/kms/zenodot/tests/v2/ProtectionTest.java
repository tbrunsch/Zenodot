package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.access.AccessListener;
import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.core.eval.AbortReason;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.CompiledExpression;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExecutionAbortedException;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SyntaxException;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Code that tries to get around access listeners and execution limits, and code that must not harm the host
 */
public class ProtectionTest
{
	/*
	 * Denied accesses
	 */
	@ParameterizedTest
	@ValueSource(strings = {
		"try { host.delete(); } finally { return 1; }",
		"while (true) { try { host.delete(); } finally { break; } } return 1;",
		"CompletableFuture.supplyAsync(() -> { host.delete(); return 1; }).handle((r, e) -> 2).join(); return 1;",
		"try { CompletableFuture.supplyAsync(() -> { host.delete(); return 1; }).join(); } catch (RuntimeException e) { } return 1;",
		"return CompletableFuture.supplyAsync(() -> { host.delete(); return 1; }).isCompletedExceptionally();",
		"for (Object o : host.iterable(() -> host.delete())) { } return 1;",
		"return \"\" + host.printable(() -> host.delete());",
		"return host.swallow(() -> host.delete());",
		"try { host.value = 5; } catch (Exception e) { } return 1;"
	})
	public void testDenialCannotBeSwallowed(String code) throws ParseException {
		Host host = new Host();
		SecurityException denial = new SecurityException("denied");
		CodeParser parser = Parsers.createCodeParser(createSettings(access -> {
			String construct = access.getConstruct().toString();
			if (construct.contains("delete") || construct.contains("value")) {
				throw denial;
			}
		}).build());
		// the future may still be running when the script ends, so the third to last case waits for it
		String text = "import java.util.concurrent.*; Host host = self(); " + code.replace("isCompletedExceptionally()", "handle((r, e) -> 2).join()");
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate(text, host));
		assertSame(denial, e.getCause());
		assertFalse(host.deleted);
		assertEquals(0, host.value);
	}

	@Test
	public void testErrorInListenerDeniesAccess() {
		Host host = new Host();
		CodeParser parser = Parsers.createCodeParser(createSettings(access -> { throw new AssertionError("bug"); }).build());
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate("delete();", host));
		assertInstanceOf(AssertionError.class, e.getCause());
		assertFalse(host.deleted);
	}

	/**
	 * Each call of a lambda after the run is checked on its own
	 */
	@Test
	public void testDenialAfterRun() throws ParseException {
		Host host = new Host();
		boolean[] deny = { false };
		CodeParser parser = Parsers.createCodeParser(createSettings(access -> {
			if (deny[0]) {
				throw new SecurityException("denied");
			}
		}).build());
		Runnable lambda = (Runnable) parser.evaluate("Runnable r = () -> { try { delete(); } finally { return; } }; return r;", host);
		deny[0] = true;
		assertThrows(RuntimeException.class, lambda::run);
		assertFalse(host.deleted);
		deny[0] = false;
		lambda.run();
		assertTrue(host.deleted);
	}

	/*
	 * Tags
	 */
	@Test
	public void testTagsOfImplementedMethods() throws Exception {
		Method accept = Consumer.class.getMethod("accept", Object.class);
		Method delete = Deletable.class.getMethod("delete");
		ParserSettings settings = createSettings(access -> {
			if (access.getTags().contains("secret")) {
				throw new SecurityException("denied");
			}
		}).tag(accept, "secret").tag(delete, "secret").reportUnknownPackages(false).build();
		for (String expression : new String[]{ "printer.accept(\"a\")", "both.delete()" }) {
			CodeParser parser = Parsers.createCodeParser(settings);
			List<ConstructUse> uses = parser.getConstructs(expression + ";", new Implementations()).getUses();
			ConstructUse lastUse = uses.get(uses.size() - 1);
			assertEquals(Collections.singleton("secret"), lastUse.getTags(), uses::toString);
			assertThrows(EvaluationException.class, () -> parser.evaluate(expression + ";", new Implementations()));
		}
	}

	@Test
	public void testArrayLengthIsNotReported() throws ParseException {
		List<Object> constructs = new ArrayList<>();
		CodeParser parser = Parsers.createCodeParser(createSettings(access -> constructs.add(access.getConstruct())).build());
		assertEquals(2, parser.evaluate("int[] a = { 1, 2 }; return a.length;"));
		assertTrue(constructs.isEmpty(), constructs::toString);
		assertTrue(parser.getConstructs("int[] a = { 1, 2 }; return a.length;", null).getUses().isEmpty());
	}

	/**
	 * What a listener denies must not be possible with a statement or operator that makes the same call
	 */
	@ParameterizedTest
	@ValueSource(strings = {
		"for (String s : this) { return s; } return 1;",
		"for (var s : this) { return s; } return 1;",
		"return \"\" + this;",
		"return this + \"\";",
		"String s = \"\"; s += this; return s;",
		"List<Integer> l = new ArrayList<>(); ((List) l).add(this); return \"\" + l.get(0);",
		"try (var r = this) { return 1; }"
	})
	public void testImplicitCalls(String code) throws Exception {
		String text = "import java.util.*; " + code;
		Resource resource = new Resource();
		ParserSettingsBuilder settings = ParserSettingsBuilder.create().accessListener(access -> {
			if (access.getInstance() == resource && !access.getTags().contains("allowed")) {
				throw new SecurityException("denied");
			}
		});
		assertThrows(EvaluationException.class, () -> Parsers.createCodeParser(settings.build()).evaluate(text, resource));
		assertEquals("", resource.log);

		// overriding methods inherit the tags
		settings.tag(Iterable.class.getMethod("iterator"), "allowed").tag(Object.class.getMethod("toString"), "allowed").tag(AutoCloseable.class.getMethod("close"), "allowed");
		Parsers.createCodeParser(settings.build()).evaluate(text, resource);
		assertFalse(resource.log.isEmpty());
	}

	@Test
	public void testReportOfImplicitCalls() throws ParseException {
		String code = "int[] a = { 1 }; for (int i : a) { } String s = \"a\" + 1 + 'b' + a + null; Integer n = 1; s += n; for (String t : this) { s += t; } return s + this;";
		List<String> accesses = new ArrayList<>();
		CodeParser parser = Parsers.createCodeParser(createSettings(access -> accesses.add(describe(code, access.getUse()))).build());
		parser.evaluate(code, new Resource());
		List<String> expected = Arrays.asList("iterator for this", "toString for this");
		assertEquals(expected, accesses);
		assertEquals(expected, parser.getConstructs(code, new Resource()).getUses().stream().filter(use -> use.getConstruct() instanceof Method).map(use -> describe(code, use)).collect(Collectors.toList()));
	}

	private static String describe(String code, ConstructUse use) {
		return ((Method) use.getConstruct()).getName() + " for " + code.substring(use.getStart(), use.getEnd());
	}

	/*
	 * Compiled texts
	 */
	@Test
	public void testCompiledTextCallsReportedMethod() throws ParseException {
		CodeParser parser = Parsers.createCodeParser(createSettings(access -> {}).build());
		CompiledExpression compiled = parser.compileForType("return describe(getValue());", Overloads.class);
		List<Object> reported = compiled.getConstructs().getUses().stream().map(ConstructUse::getConstruct).collect(Collectors.toList());
		assertTrue(reported.toString().contains("describe(java.lang.Object)"), reported::toString);
		assertEquals("Object", compiled.evaluate(new SpecialOverloads()));
		assertThrows(IllegalArgumentException.class, () -> compiled.evaluate("wrong type"));
	}

	/*
	 * Analysis and code completion
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testAnalysisDoesNotCallToString(EvaluationMode mode) throws ParseException {
		Host host = new Host();
		ExpressionParser parser = Parsers.createExpressionParser(createSettings(access -> {}).evaluationMode(mode).build());
		parser.getConstructs("\"\" + this", host);
		assertEquals(0, host.numToStringCalls);
		if (mode != EvaluationMode.DYNAMIC_TYPING) {
			parser.getCompletions("(\"\" + this).len", 15, host);
			assertEquals(0, host.numToStringCalls);
		}
	}

	/*
	 * Limits
	 */
	@Test
	public void testTimeoutWithSlowCalls() {
		CodeParser parser = Parsers.createCodeParser(createSettings(access -> {})
			.timeout(Duration.ofMillis(100))
			.build());
		Host host = new Host();
		ExecutionAbortedException e = assertThrows(ExecutionAbortedException.class, () -> parser.evaluate("while (true) { sleep(20); }", host));
		assertEquals(AbortReason.TIMEOUT, e.getReason());
		assertTrue(host.numSleepCalls <= 6, host.numSleepCalls + " calls");
	}

	/**
	 * The timeout does not apply to the parser, so its effort must not explode. Each {@code '<'} could start type arguments.
	 */
	@ParameterizedTest
	@ValueSource(strings = {"a<", "a.<", "a<b,", "a<b[", "(a<"})
	public void testManyPossibleTypeArguments(String part) {
		CodeParser parser = Parsers.createCodeParser(ParserSettingsBuilder.create().build());
		String condition = String.join("", Collections.nCopies(700, part)) + "a";
		if (part.equals("a<")) {
			// now, all type arguments are complete, and only "::" is missing
			String closedCondition = condition + String.join("", Collections.nCopies(700, ">")) + "a";
			assertParsedQuickly(parser, closedCondition);
		}
		assertParsedQuickly(parser, condition);
	}

	private static void assertParsedQuickly(CodeParser parser, String condition) {
		String code = String.join("", Collections.nCopies(15, "b = " + condition + "; "));
		assertTimeoutPreemptively(Duration.ofSeconds(10), () -> assertThrows(ParseException.class, () -> parser.evaluate(code, null)));
	}

	@Test
	public void testTypesThatGrowExponentially() throws ParseException {
		StringBuilder code = new StringBuilder("import java.util.*; var a0 = Collections.singletonMap(1, 1);");
		for (int i = 0; i < 60; i++) {
			code.append("var a").append(i + 1).append(" = Collections.singletonMap(").append(i).append(", Collections.singletonMap(a").append(i).append(", a").append(i).append("));");
		}
		CodeParser parser = Parsers.createCodeParser(ParserSettingsBuilder.create().build());
		assertTimeoutPreemptively(Duration.ofSeconds(20), () -> parser.getConstructs(code + "return a60;", null));
	}

	@Test
	public void testDeeplyNestedGenericCalls() throws ParseException {
		StringBuilder collector = new StringBuilder("Collectors.toList()");
		for (int i = 0; i < 40; i++) {
			collector.insert(0, "Collectors.collectingAndThen(").append(", x -> x)");
		}
		String nestedMaps = "Collectors.counting()";
		for (int i = 0; i < 40; i++) {
			nestedMaps = "Collectors.groupingBy(s" + i + " -> s" + i + ", " + nestedMaps + ")";
		}
		String nestedNull = "null";
		for (int i = 0; i < 40; i++) {
			nestedNull = "Objects.requireNonNull(" + nestedNull + ")";
		}
		CodeParser parser = Parsers.createCodeParser(ParserSettingsBuilder.create().build());
		String start = "import java.util.*; import java.util.stream.*; return Arrays.asList(\"a\").stream().collect(";
		for (String argument : new String[]{ collector.toString(), nestedMaps, nestedNull }) {
			assertTimeoutPreemptively(Duration.ofSeconds(20), () -> parser.getConstructs(start + argument + ");", null));
		}
	}

	/*
	 * Exceptions of called code
	 */
	@ParameterizedTest
	@ValueSource(strings = { "brokenIterable(0)", "brokenIterable(1)", "brokenIterable(2)", "brokenIterable(3)" })
	public void testExceptionInIterator(String iterable) throws ParseException {
		CodeParser parser = Parsers.createCodeParser(createSettings(access -> {}).build());
		assertEquals("caught", parser.evaluate("try { for (Object o : " + iterable + ") { } } catch (RuntimeException e) { return \"caught\"; } return null;", new Host()));
		assertThrows(EvaluationException.class, () -> parser.evaluate("for (Object o : " + iterable + ") { }", new Host()));
	}

	/**
	 * Every prefix of a text can be entered in an editor
	 */
	@Test
	public void testIncompleteTexts() {
		String text = "import java.util.*; final int f ( final int a , String ... s ) throws Exception { return a ; } "
			+ "try { int [ ] x = new int [ 3 ] ; } catch ( RuntimeException e ) { } finally { } "
			+ "for ( int i = 0 ; i < 3 ; i ++ ) { continue ; } for ( var v : x ) { } while ( true ) { break ; } do { } while ( false ) ; "
			+ "switch ( 1 ) { case 1 : break ; default : } int y = switch ( 1 ) { default -> { yield 1 ; } } ; "
			+ "if ( true ) { } else { } Runnable r = ( ) -> { } ; Object o = ( Object ) new ArrayList < ? extends String > ( ) ; o = String :: valueOf ; throw null ;";
		CodeParser parser = Parsers.createCodeParser(ParserSettingsBuilder.create().build());
		for (int end = 0; end < text.length(); end++) {
			String prefix = text.substring(0, end);
			assertDoesNotThrow(() -> parser.getConstructs(prefix, null), prefix);
		}
		assertThrows(SyntaxException.class, () -> parser.evaluate("try "));
	}

	private static ParserSettingsBuilder createSettings(AccessListener listener) {
		return ParserSettingsBuilder.create()
			.importClasses(Host.class)
			.accessListener(listener);
	}

	public static class Host
	{
		public int	value;
		boolean		deleted;
		int			numToStringCalls;
		int			numSleepCalls;

		public Host self() {
			return this;
		}

		public void delete() {
			deleted = true;
		}

		public void sleep(int millis) throws InterruptedException {
			numSleepCalls++;
			Thread.sleep(millis);
		}

		public int swallow(Runnable runnable) {
			try {
				runnable.run();
			} catch (Throwable ignored) {
				/* what this test is about */
			}
			return 1;
		}

		public Iterable<Object> iterable(Runnable runnable) {
			return () -> {
				swallow(runnable);
				return Collections.emptyIterator();
			};
		}

		public Object printable(Runnable runnable) {
			return new Object() {
				@Override
				public String toString() {
					swallow(runnable);
					return "";
				}
			};
		}

		public Iterable<Object> brokenIterable(int failingCall) {
			return () -> {
				if (failingCall == 0) {
					throw new IllegalStateException("iterator");
				}
				return failingCall == 1 ? null : new Iterator<Object>() {
					@Override
					public boolean hasNext() {
						if (failingCall == 2) {
							throw new IllegalStateException("hasNext");
						}
						return true;
					}

					@Override
					public Object next() {
						throw new IllegalStateException("next");
					}
				};
			};
		}

		@Override
		public String toString() {
			numToStringCalls++;
			return "Host";
		}
	}

	public interface Deletable
	{
		void delete();
	}

	public static class Implementation
	{
		public void delete() {}
	}

	public static class Both extends Implementation implements Deletable {}

	public static class Printer implements Consumer<String>
	{
		@Override
		public void accept(String s) {}
	}

	public static class Implementations
	{
		public final Printer	printer	= new Printer();
		public final Both		both	= new Both();
	}

	public static class Overloads
	{
		public Object getValue() {
			return "a";
		}

		public String describe(Object o) {
			return "Object";
		}
	}

	public static class SpecialOverloads extends Overloads
	{
		public String describe(String s) {
			return "String";
		}

		@Override
		public String getValue() {
			return "a";
		}
	}

	public static class Resource implements Iterable<String>, AutoCloseable
	{
		String	log	= "";

		@Override
		public Iterator<String> iterator() {
			log += "iterator ";
			return Collections.singletonList("a").iterator();
		}

		@Override
		public String toString() {
			log += "toString ";
			return "resource";
		}

		@Override
		public void close() {
			log += "close ";
		}
	}
}
