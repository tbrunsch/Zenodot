package dd.kms.zenodot.tests.tagfiles;

import dd.kms.zenodot.v2.core.parser.Diagnostic;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParserBuilder;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.tagfiles.AllowList;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

public class AllowListTest
{
	private static final String		FILE		= String.join("\n",
		"@tag read -> allowed",
		"C#getName() read",
		"C#rename(*) allowed",
		"C#unit      allowed",
		"C#delete()  deleting");

	private static final AllowList	ALLOW_LIST	= AllowList.forTag("allowed");

	@Test
	public void testAllowedScript() throws Exception {
		CodeParser parser = createParserBuilder(EvaluationMode.MIXED).createCodeParser();
		String script = "java.lang.String s = c.getName(); c.rename(s, 1); c.unit = \"V\"; return c.getName();";
		assertEquals(0, ALLOW_LIST.check(parser, script).size());
		assertEquals("a1", parser.evaluate(script));
	}

	/**
	 * A tag alone does not allow anything, neither does a missing one
	 */
	@Test
	public void testDeniedScript() {
		CodeParser parser = createParserBuilder(EvaluationMode.MIXED).createCodeParser();
		String script = "c.delete(); c.rename(\"b\"); if (c.id == 1) { new Channel(); }";
		List<Diagnostic> problems = ALLOW_LIST.check(parser, script);
		assertEquals("delete, id, Channel", problems.stream().map(p -> script.substring(p.getStart(), p.getEnd())).collect(Collectors.joining(", ")));
		assertTrue(problems.get(0).getMessage().endsWith("Channel.delete() is not allowed"), problems.get(0).getMessage());
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate(script));
		assertInstanceOf(SecurityException.class, e.getCause());
	}

	/**
	 * An error can hide accesses, so it must be reported even if all other accesses are allowed
	 */
	@Test
	public void testScriptWithError() {
		CodeParser parser = createParserBuilder(EvaluationMode.MIXED).createCodeParser();
		assertEquals(1, ALLOW_LIST.check(parser, "c.foo().delete();").size());
		assertFalse(ALLOW_LIST.check(parser, "c.getName(;").isEmpty());
		assertEquals(2, ALLOW_LIST.check(parser, "c.delete(); c.foo().delete();").size());
	}

	@Test
	public void testDynamicTyping() {
		ExpressionParser parser = createParserBuilder(EvaluationMode.DYNAMIC_TYPING).createExpressionParser();
		// list.get(0) is an Object, so the analysis does not know which getName() is meant
		List<Diagnostic> problems = AllowList.forTag("list").check(parser, "list.get(0).getName()");
		assertEquals(1, problems.size());
		assertTrue(problems.get(0).getMessage().contains("cannot be checked"), problems.get(0).getMessage());
	}

	@Test
	public void testThisValue() {
		CodeParser parser = createParserBuilder(EvaluationMode.MIXED).createCodeParser();
		assertEquals(0, ALLOW_LIST.check(parser, "getName();", new Channel()).size());
		assertEquals(1, ALLOW_LIST.check(parser, "delete();", new Channel()).size());
	}

	/**
	 * {@code synchronized} can block threads of the application, so it needs an entry with the class of its node
	 */
	@Test
	public void testSynchronized() throws Exception {
		String script = "synchronized (c) { c.getName(); }";
		CodeParser parser = createParserBuilder(EvaluationMode.MIXED).createCodeParser();
		assertEquals(1, ALLOW_LIST.check(parser, script).size());
		CodeParser tolerantParser = Parsers.createParserBuilder(ParserSettingsBuilder.create()
			.extension(JavaTagFileTest.load(FILE + "\ndd.kms.zenodot.v2.java.syntax.nodes.SynchronizedNode allowed"))
			.extension(ALLOW_LIST)
			.build()).variables(JavaTagFileTest.createVariables()).createCodeParser();
		assertEquals(0, ALLOW_LIST.check(tolerantParser, script).size());
		tolerantParser.evaluate(script);
	}

	private static ParserBuilder createParserBuilder(EvaluationMode mode) {
		try {
			return Parsers.createParserBuilder(ParserSettingsBuilder.create()
				.evaluationMode(mode)
				.importClasses(Channel.class)
				.extension(JavaTagFileTest.load(FILE + "\njava.util.List#get(int) list"))
				.extension(ALLOW_LIST)
				.build()).variables(JavaTagFileTest.createVariables());
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}
}
