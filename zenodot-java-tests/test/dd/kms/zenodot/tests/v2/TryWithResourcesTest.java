package dd.kms.zenodot.tests.v2;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodot.v2.core.access.AccessListener;
import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.SyntaxException;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The {@code try} statement with resources. The expected results have been checked with javac 17.
 */
public class TryWithResourcesTest
{
	@Test
	public void testOrder() throws ParseException {
		assertLog("+a +b body -b -a finally ",	"try (Resource a = open(\"a\"); Resource b = open(\"b\")) { log(\"body\"); } finally { log(\"finally\"); }");
		assertLog("+a -a catch ",				"try (Resource a = open(\"a\")) { throw new IllegalStateException(); } catch (IllegalStateException e) { log(\"catch\"); }");
		assertLog("+a -a ",						"try (Resource a = open(\"a\");) { }");
		// an exception while opening the second resource closes the first one
		assertLog("+a -a catch ",				"try (Resource a = open(\"a\"); Resource b = fail()) { log(\"body\"); } catch (IOException e) { log(\"catch\"); }");
		assertLog("+a -a +a -a ",				"for (int i = 0; i < 5; i++) { try (Resource a = open(\"a\")) { if (i == 0) { continue; } break; } }");
	}

	@Test
	public void testResources() throws ParseException {
		assertLog("+a body -a ",	"Resource a = open(\"a\"); try (a) { log(\"body\"); }");
		assertLog("+a +b body -b -a ",	"resource = open(\"a\"); try (this.resource; @Deprecated final var b = open(\"b\")) { log(\"body\"); }");
		assertLog("body lambda ",	"try (AutoCloseable c = () -> log(\"lambda\")) { log(\"body\"); }");
		assertLog("null -a ",		"try (AutoCloseable a = () -> log(\"-a\"); AutoCloseable b = null) { log(\"\" + b); }");
		assertEquals(5, evaluate("try (Resource a = open(\"a\")) { return 5; }", new Host()));
		// a return in the body is one on each path
		assertEquals(5, evaluate("Callable<Integer> c = () -> { try (Resource a = open(\"a\")) { return 5; } }; return c.call();", new Host()));
	}

	@Test
	public void testExceptionsOfClose() throws ParseException {
		String failing = "AutoCloseable c = () -> { throw new IOException(\"close\"); }";
		assertEquals("close",	evaluate("try (" + failing + ") { return 1; } catch (Exception e) { return e.getMessage(); }", new Host()));
		assertEquals("body, suppressed: close",	evaluate("try (" + failing + ") { throw new IOException(\"body\"); } catch (Exception e) { return e.getMessage() + \", suppressed: \" + e.getSuppressed()[0].getMessage(); }", new Host()));
		assertEquals("Self-suppression not permitted",	evaluate("RuntimeException x = new RuntimeException(); try (AutoCloseable c = () -> { throw x; }) { throw x; } catch (RuntimeException e) { return e.getMessage(); }", new Host()));
	}

	@Test
	public void testErrors() {
		SemanticException wrongType = assertThrows(SemanticException.class, () -> evaluate("try (String s = \"a\") { }", new Host()));
		assertTrue(wrongType.getMessage().contains("Expected an AutoCloseable as resource, but found 'java.lang.String'"), wrongType.getMessage());
		assertThrows(SemanticException.class, () -> evaluate("try (Resource a = open(\"a\")) { a = null; }", new Host()));
		assertThrows(SemanticException.class, () -> evaluate("try (Resource a = open(\"a\")) { } finally { a.toString(); }", new Host()));
		assertThrows(SyntaxException.class, () -> evaluate("try () { }", new Host()));
		assertThrows(SyntaxException.class, () -> evaluate("try (Resource a) { }", new Host()));
		SyntaxException noVariable = assertThrows(SyntaxException.class, () -> evaluate("try (open(\"a\")) { }", new Host()));
		assertTrue(noVariable.getMessage().contains("Expected the declaration or the name of a variable"), noVariable.getMessage());
		// a wrong resource does not hide errors in the body, and causes no further ones
		SemanticException e = assertThrows(SemanticException.class, () -> evaluate("try (Resource a = 5) { a.toString(); foo(); }", new Host()));
		assertEquals(2, e.getErrors().size(), e.getErrors()::toString);
	}

	/**
	 * In contrast to the calls of an iterator, {@code close()} has an effect the host may want to prevent
	 */
	@Test
	public void testCloseIsAnAccess() throws Exception {
		Method close = Resource.class.getMethod("close");
		String code = "try (Resource a = open(\"a\")) { log(\"body\"); }";
		List<ConstructUse> uses = createParser(access -> {}).getConstructs(code, new Host()).getUses();
		assertEquals(1, uses.stream().filter(use -> use.getConstruct().equals(close) && use.getStart() == code.indexOf("Resource")).count(), uses::toString);

		Host host = new Host();
		CodeParser parser = createParser(access -> {
			if (access.getConstruct().equals(close)) {
				throw new SecurityException("not allowed");
			}
		});
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate("try { " + code + " } catch (Throwable t) { log(\"catch\"); }", host));
		assertSame(SecurityException.class, e.getCause().getClass());
		assertEquals("+a body ", host.log.toString());
	}

	/**
	 * Like in a {@code finally} block, nothing is executed after a denied access
	 */
	@Test
	public void testNoCloseAfterDeniedAccess() {
		Host host = new Host();
		CodeParser parser = createParser(access -> {
			if (access.getConstruct().toString().contains("log")) {
				throw new SecurityException("not allowed");
			}
		});
		assertThrows(EvaluationException.class, () -> parser.evaluate("try (Resource a = open(\"a\")) { log(\"body\"); }", host));
		assertEquals("+a ", host.log.toString());
	}

	@Test
	public void testCompletion() throws ParseException {
		assertCompletion("open(String)",	"try (Resource a = ope");
		assertCompletion("name",			"try (Resource a = open(\"a\")) { a.na");
		assertCompletion("resource",		"try (resou");
	}

	private static void assertCompletion(String expectedCompletion, String code) throws ParseException {
		List<String> completions = createParser(access -> {}).getCompletions(code, code.length(), new Host()).stream().map(CodeCompletion::toString).collect(Collectors.toList());
		assertTrue(completions.contains(expectedCompletion), completions::toString);
	}

	private static void assertLog(String expectedLog, String code) throws ParseException {
		Host host = new Host();
		assertNull(evaluate(code, host));
		assertEquals(expectedLog, host.log.toString());
	}

	private static Object evaluate(String code, Host host) throws ParseException {
		return createParser(access -> {}).evaluate(code, host);
	}

	private static CodeParser createParser(AccessListener listener) {
		return Parsers.createCodeParser(ParserSettingsBuilder.create()
			.importPackages("java.io", "java.util.concurrent")
			.importClasses(ImmutableList.of(Resource.class))
			.accessListener(listener)
			.build());
	}

	public static class Host
	{
		final StringBuilder	log	= new StringBuilder();
		public Resource		resource;

		public Resource open(String name) {
			log("+" + name);
			return new Resource(this, name);
		}

		public Resource fail() throws IOException {
			throw new IOException();
		}

		public void log(String text) {
			log.append(text).append(" ");
		}
	}

	public static class Resource implements AutoCloseable
	{
		private final Host	host;
		public final String	name;

		Resource(Host host, String name) {
			this.host = host;
			this.name = name;
		}

		@Override
		public void close() {
			host.log("-" + name);
		}
	}
}
