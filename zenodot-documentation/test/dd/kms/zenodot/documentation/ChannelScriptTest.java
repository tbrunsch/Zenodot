package dd.kms.zenodot.documentation;

import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.core.parser.Diagnostic;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExecutionAbortedException;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.syntax.JavaGrammar;
import dd.kms.zenodot.v2.java.syntax.nodes.MethodCallNode;
import dd.kms.zenodot.v2.java.types.JavaTypes;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The script of {@code docs/Introduction.md} that counts channels, and what the document says about running such scripts
 */
public class ChannelScriptTest
{
	private static final String	SCRIPT	= String.join("\n",
		"int count = 0;",
		"for (var channel : channels) {",
		"    if (channel.getName().startsWith(\"A\")) { count++; }",
		"}",
		"return count;");

	@Test
	public void testTreeOfMethodCall() {
		MethodCallNode call = (MethodCallNode) Parser.parseExpression(JavaGrammar.builder().build(), "channel.getName()").getRoot();
		assertEquals("channel", ((NameNode) call.getTarget()).getName());
		assertEquals("getName", call.getName().getName());
		assertEquals(Collections.emptyList(), call.getArguments());
	}

	@Test
	public void testScript() throws ParseException {
		assertEquals(2, createParser(ParserSettingsBuilder.create()).evaluate(SCRIPT));
	}

	/**
	 * The errors are found before the script runs, a syntax error does not hide a semantic one
	 */
	@Test
	public void testErrors() {
		Set<String> accesses = new LinkedHashSet<>();
		CodeParser parser = createParser(ParserSettingsBuilder.create().accessListener(access -> accesses.add(access.getConstruct().toString())));
		SemanticException e = assertThrows(SemanticException.class, () -> parser.evaluate(SCRIPT.replace("getName", "getNam").replace("return count;", "return count +;")));
		List<String> messages = e.getErrors().stream().map(Diagnostic::getMessage).collect(Collectors.toList());
		assertEquals(Arrays.asList("Unknown method 'getNam'", "Expected an expression, but found ';'"), messages);
		assertEquals(3, e.getTextPosition().getLine());
		assertTrue(accesses.isEmpty());
	}

	@Test
	public void testCompletion() throws ParseException {
		int caretPosition = SCRIPT.indexOf("getName") + "get".length();
		String text = SCRIPT.replace("getName", "get");
		assertTrue(createParser(ParserSettingsBuilder.create()).getCompletions(text, caretPosition).stream().anyMatch(completion -> completion.toString().equals("getName()")));
	}

	@Test
	public void testListener() throws ParseException {
		List<String> accesses = new ArrayList<>();
		CodeParser parser = createParser(ParserSettingsBuilder.create().accessListener(access -> accesses.add(access.getConstruct().toString())));
		parser.evaluate(SCRIPT);
		assertEquals(7, accesses.size());
		assertTrue(accesses.get(0).endsWith(".iterator()"), accesses.get(0));
		assertTrue(accesses.get(1).endsWith("Channel.getName()"), accesses.get(1));
		assertTrue(accesses.get(2).endsWith("String.startsWith(java.lang.String)"), accesses.get(2));

		CodeParser denyingParser = createParser(ParserSettingsBuilder.create().tag(Channel.class, "measurement").accessListener(access -> {
			if (!access.getTags(true).contains("measurement")) {
				throw new SecurityException("not allowed");
			}
		}));
		EvaluationException e = assertThrows(EvaluationException.class, () -> denyingParser.evaluate(SCRIPT));
		assertInstanceOf(SecurityException.class, e.getCause());
	}

	/**
	 * An unknown type argument is no error, but the type is checked at runtime
	 */
	@Test
	public void testUnknownTypeArgument() throws ParseException {
		CodeParser parser = createParser(ParserSettingsBuilder.create().importClasses(Channel.class));
		assertEquals("A1", parser.evaluate("java.util.List list = channels; Channel channel = list.get(0); return channel.getName();"));
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate("java.util.List list = channels; String s = list.get(0); return s;"));
		assertInstanceOf(ClassCastException.class, e.getCause());
	}

	@Test
	public void testTimeout() {
		CodeParser parser = createParser(ParserSettingsBuilder.create().timeout(Duration.ofMillis(100)));
		for (String text : new String[]{ "while (true) { }", "while (true) { try { while (true) { } } catch (Throwable t) { } }", "int f(int i) { return i == 0 ? 0 : f(i - 1) + f(i - 1); } return f(50);" }) {
			assertThrows(ExecutionAbortedException.class, () -> parser.evaluate(text), text);
		}
	}

	private static CodeParser createParser(ParserSettingsBuilder settings) {
		List<Channel> channels = Arrays.asList(new Channel("A1"), new Channel("B1"), new Channel("A2"));
		Variables variables = Variables.create().createVariable("channels", JavaTypes.parameterized(List.class, Channel.class), channels, true);
		return Parsers.createParserBuilder(settings.build()).variables(variables).createCodeParser();
	}

	public static class Channel
	{
		private final String	name;

		Channel(String name) {
			this.name = name;
		}

		public String getName() {
			return name;
		}
	}
}
