package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.access.Access;
import dd.kms.zenodot.v2.core.access.AccessKind;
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
import dd.kms.zenodot.v2.java.syntax.nodes.SynchronizedNode;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The {@code synchronized} statement. The expected results have been checked with javac 17.
 */
public class SynchronizedTest
{
	@Test
	public void testLockIsHeldInBodyOnly() throws ParseException {
		Object lock = new Object();
		assertEquals(true, evaluate("synchronized (this) { return Thread.holdsLock(this); }", lock));
		assertFalse(Thread.holdsLock(lock));
		assertEquals(false, evaluate("synchronized (this) { } return Thread.holdsLock(this);", lock));
		assertEquals(false, evaluate("try { synchronized (this) { throw new RuntimeException(); } } catch (RuntimeException e) { return Thread.holdsLock(this); }", lock));
	}

	@Test
	public void testControlFlow() throws ParseException {
		assertEquals(3, evaluate("int n = 0; for (int i = 0; i < 5; i++) { synchronized (\"a\") { if (i == 3) { break; } n++; } } return n;"));
		// the body is a scope of its own
		assertEquals(8, evaluate("int x = 1; synchronized (\"a\") { int y = 2; x += y; } int y = 5; return x + y;"));
		// a return in the body is one on each path
		assertEquals(3, evaluate("java.util.function.Supplier<Integer> s = () -> { synchronized (String.class) { return 3; } }; return s.get();"));
	}

	/**
	 * A lock affects threads of the host, so an allow list must be able to forbid it
	 */
	@Test
	public void testAccessListener() throws ParseException {
		List<Access> accesses = new ArrayList<>();
		CodeParser parser = Parsers.createCodeParser(ParserSettingsBuilder.create().accessListener(accesses::add).build());
		Object lock = new Object();
		String code = "int i = 0; synchronized (this) { i++; } return i;";
		assertEquals(1, parser.evaluate(code, lock));
		assertEquals(1, accesses.size());
		assertSame(SynchronizedNode.class, accesses.get(0).getConstruct());
		assertSame(AccessKind.CALL, accesses.get(0).getKind());
		assertSame(lock, accesses.get(0).getInstance());

		List<ConstructUse> uses = parser.getConstructs(code, lock).getUses();
		assertEquals(1, uses.size());
		assertSame(SynchronizedNode.class, uses.get(0).getConstruct());
		assertEquals("synchronized (this) { i++; }", code.substring(uses.get(0).getStart(), uses.get(0).getEnd()));
	}

	@Test
	public void testAllowList() throws ParseException {
		AccessListener listener = access -> {
			assertFalse(Thread.holdsLock(access.getInstance()));
			if (!access.getTags().contains("allowed")) {
				throw new SecurityException("denied");
			}
		};
		String code = "try { synchronized (this) { return 1; } } catch (Throwable t) { return 2; }";
		CodeParser denyingParser = Parsers.createCodeParser(ParserSettingsBuilder.create().accessListener(listener).build());
		EvaluationException e = assertThrows(EvaluationException.class, () -> denyingParser.evaluate(code, new Object()));
		assertSame(SecurityException.class, e.getCause().getClass());
		CodeParser allowingParser = Parsers.createCodeParser(ParserSettingsBuilder.create().accessListener(listener).tag(SynchronizedNode.class, "allowed").build());
		assertEquals(1, allowingParser.evaluate(code, new Object()));
	}

	@Test
	public void testErrors() {
		EvaluationException e = assertThrows(EvaluationException.class, () -> evaluate("Object o = null; synchronized (o) { }"));
		assertSame(NullPointerException.class, e.getCause().getClass());
		assertThrows(SemanticException.class, () -> evaluate("synchronized (null) { }"));
		SemanticException primitive = assertThrows(SemanticException.class, () -> evaluate("synchronized (5) { }"));
		assertTrue(primitive.getMessage().contains("Expected an object as lock, but found 'int'"), primitive.getMessage());
		assertThrows(SyntaxException.class, () -> evaluate("synchronized (\"a\") return 1;"));
		// the modifier is still reported as such
		SyntaxException modifier = assertThrows(SyntaxException.class, () -> evaluate("synchronized int f() { return 1; } return f();"));
		assertTrue(modifier.getMessage().contains("Modifier 'synchronized' is not allowed here"), modifier.getMessage());
	}

	@Test
	public void testCompletion() throws ParseException {
		String code = "String text = \"a\"; synchronized (text) { int length = text.len";
		assertTrue(createParser().getCompletions(code, code.length()).stream().map(CodeCompletion::toString).anyMatch("length()"::equals));
	}

	private static Object evaluate(String code) throws ParseException {
		return evaluate(code, null);
	}

	private static Object evaluate(String code, Object thisValue) throws ParseException {
		return createParser().evaluate(code, thisValue);
	}

	private static CodeParser createParser() {
		return Parsers.createCodeParser(ParserSettingsBuilder.create().build());
	}
}
