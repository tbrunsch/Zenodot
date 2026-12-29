package dd.kms.zenodot.documentation;

import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.core.parser.Diagnostic;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.CompiledExpression;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExecutionAbortedException;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.JavaParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.ResolverBuilder;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.eval.NodeHandler;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.syntax.nodes.FieldAccessNode;
import dd.kms.zenodot.v2.java.syntax.nodes.IfNode;
import dd.kms.zenodot.v2.java.syntax.nodes.LambdaNode;
import dd.kms.zenodot.v2.java.syntax.nodes.MethodCallNode;
import dd.kms.zenodot.v2.java.types.JavaTypes;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The examples of {@code docs/IntroductionJava.md}
 */
public class JavaIntroductionTest
{
	private static final String	SCRIPT	= String.join("\n",
		"int count = 0;",
		"for (var channel : channels) {",
		"    if (channel.getName().startsWith(\"A\")) { count++; }",
		"}",
		"return count;");

	private static final String	FILTER	= "channels.stream().filter(c -> c.getName().startsWith(\"A\")).count()";

	/*
	 * Values and runs
	 */
	private static <N extends Node> void trace(ResolverBuilder resolver, Class<N> nodeClass, List<String> log) {
		NodeHandler<? super N> handler = resolver.getHandler(nodeClass);
		resolver.handler(nodeClass, (node, ctx) -> {
			Value value = handler.evaluate(node, ctx);
			String run = ctx.isExecution() ? "execution" : "analysis";
			log.add(run + ": " + ctx.getText().substring(node.getStart(), node.getEnd()) + " -> " + value);
			return value;
		});
	}

	@Test
	public void testValuesOfScript() throws ParseException {
		List<String> log = new ArrayList<>();
		ParserSettingsBuilder settings = ParserSettingsBuilder.create().extension((grammar, resolver) -> {
			trace(resolver, NameNode.class, log);
			trace(resolver, MethodCallNode.class, log);
		});
		assertEquals(2, createCodeParser(settings).evaluate(SCRIPT));
		String channelType = Channel.class.getTypeName().replace('$', '.');
		assertEquals(Arrays.asList(
			"analysis: channels -> indeterminate (java.util.List<" + channelType + ">)",
			"analysis: channel -> indeterminate (" + channelType + ")",
			"analysis: channel.getName() -> indeterminate (java.lang.String)",
			"analysis: channel.getName().startsWith(\"A\") -> indeterminate (boolean)",
			"analysis: count -> indeterminate (int)",
			"analysis: count -> indeterminate (int)"
		), log.stream().filter(line -> line.startsWith("analysis")).collect(Collectors.toList()));
		assertEquals(Arrays.asList("A1 (java.lang.String)", "B1 (java.lang.String)", "A2 (java.lang.String)"), log.stream()
			.filter(line -> line.startsWith("execution: channel.getName() -> "))
			.map(line -> line.substring("execution: channel.getName() -> ".length()))
			.collect(Collectors.toList()));
	}

	@Test
	public void testBodyIsAnalysedOnce() throws ParseException {
		List<String> log = new ArrayList<>();
		createCodeParser(ParserSettingsBuilder.create().extension((grammar, resolver) -> trace(resolver, IfNode.class, log))).evaluate(SCRIPT);
		assertEquals(1, log.stream().filter(line -> line.startsWith("analysis")).count());
		assertEquals(3, log.stream().filter(line -> line.startsWith("execution")).count());
	}

	@Test
	public void testErrorsOfAnalysis() {
		assertErrors("int n = channels.siz(); int m = n + 1; return m.foo();", "Unknown method 'siz'", "Unknown method 'foo'");
		assertErrors("var n = channels.siz(); return n + 1;", "Unknown method 'siz'", "Cannot resolve symbol 'n'");
		assertErrors("if (false) { channels.foo(); }", "Unknown method 'foo'");
	}

	/*
	 * Names
	 */
	@Test
	public void testQualifiedName() throws ParseException {
		List<String> log = new ArrayList<>();
		createExpressionParser(EvaluationMode.STATIC_TYPING, ParserSettingsBuilder.create().extension((grammar, resolver) -> {
			trace(resolver, NameNode.class, log);
			trace(resolver, FieldAccessNode.class, log);
			trace(resolver, MethodCallNode.class, log);
		})).evaluate("java.util.Collections.emptyList()");
		assertEquals(Arrays.asList(
			"execution: java -> package java",
			"execution: java.util -> package java.util",
			"execution: java.util.Collections -> type java.util.Collections",
			"execution: java.util.Collections.emptyList() -> [] (java.util.List<?>)"
		), log.stream().filter(line -> line.startsWith("execution")).collect(Collectors.toList()));
	}

	/*
	 * Types
	 */
	@Test
	public void testTypesOfLambda() throws ParseException {
		List<String> log = new ArrayList<>();
		ExpressionParser parser = createExpressionParser(EvaluationMode.STATIC_TYPING, ParserSettingsBuilder.create().extension((grammar, resolver) -> {
			trace(resolver, LambdaNode.class, log);
			trace(resolver, MethodCallNode.class, log);
		}));
		assertEquals(2L, parser.evaluate(FILTER));
		String channelType = Channel.class.getTypeName().replace('$', '.');
		assertTrue(log.contains("analysis: channels.stream() -> indeterminate (java.util.stream.Stream<" + channelType + ">)"));
		assertTrue(log.contains("analysis: c -> c.getName().startsWith(\"A\") -> indeterminate (java.util.function.Predicate<? super " + channelType + ">)"));

		log.clear();
		parser.evaluate("channels.stream().map(c -> c.getName())");
		assertTrue(log.contains("analysis: channels.stream().map(c -> c.getName()) -> indeterminate (java.util.stream.Stream<java.lang.String>)"));
	}

	@Test
	public void testUnknownTypeArguments() throws ParseException {
		CodeParser parser = createCodeParser(ParserSettingsBuilder.create().importClasses(Channel.class));
		assertErrors("return rawChannels.get(0).getName();", "Unknown method 'getName'");
		assertEquals("A1", parser.evaluate("Channel channel = rawChannels.get(0); return channel.getName();"));
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate("String s = rawChannels.get(0);"));
		assertInstanceOf(ClassCastException.class, e.getCause());
	}

	/*
	 * Statements and exceptions
	 */
	@Test
	public void testScopesAndJumps() {
		assertErrors("for (var channel : channels) { } return channel;", "Cannot resolve symbol 'channel'");
		assertErrors("int count = 1; for (var channel : channels) { int count = 2; }", "Variable 'count' is already defined");
		assertErrors("for (var channel : channels) { break; } break;", "'break' outside of a loop or switch");
		assertErrors("for (var channel : channels) { Runnable r = () -> { break; }; }", "'break' outside of a loop or switch");
	}

	@Test
	public void testExceptions() throws ParseException {
		CodeParser parser = createCodeParser(ParserSettingsBuilder.create().timeout(Duration.ofMillis(200)).accessListener(access -> {
			if (access.getConstruct().toString().contains("clear")) {
				throw new SecurityException("not allowed");
			}
		}));
		assertEquals("none", parser.evaluate("try { return channels.get(7).getName(); } catch (IndexOutOfBoundsException e) { return \"none\"; }"));

		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate("return channels.get(7).getName();"));
		assertInstanceOf(IndexOutOfBoundsException.class, e.getCause());

		e = assertThrows(EvaluationException.class, () -> parser.evaluate("try { channels.clear(); } catch (Throwable t) { }"));
		assertInstanceOf(SecurityException.class, e.getCause());

		assertThrows(ExecutionAbortedException.class, () -> parser.evaluate("try { while (true) { } } catch (Throwable t) { }"));
	}

	/*
	 * Expressions
	 */
	@Test
	public void testEvaluationModes() throws ParseException {
		ExpressionParser staticParser = createExpressionParser(EvaluationMode.STATIC_TYPING, ParserSettingsBuilder.create());
		ExpressionParser mixedParser = createExpressionParser(EvaluationMode.MIXED, ParserSettingsBuilder.create());
		ExpressionParser dynamicParser = createExpressionParser(EvaluationMode.DYNAMIC_TYPING, ParserSettingsBuilder.create());

		assertThrows(SemanticException.class, () -> staticParser.evaluate("device.lastValue.length()"));
		assertEquals(3, mixedParser.evaluate("device.lastValue.length()"));
		assertEquals(3, dynamicParser.evaluate("device.lastValue.length()"));

		assertThrows(SemanticException.class, () -> staticParser.evaluate("device.read().length()"));
		assertThrows(SemanticException.class, () -> mixedParser.evaluate("device.read().length()"));
		assertEquals(3, dynamicParser.evaluate("device.read().length()"));

		for (ExpressionParser parser : Arrays.asList(staticParser, mixedParser, dynamicParser)) {
			assertEquals(false, parser.evaluate("device.isOpen() && device.channel.next != null"));
			assertThrows(EvaluationException.class, () -> parser.evaluate("device.channel.next"));
		}

		assertFalse(complete(staticParser, "device.lastValue.len|").contains("length()"));
		assertTrue(complete(mixedParser, "device.lastValue.len|").contains("length()"));
		assertFalse(complete(mixedParser, "device.read().len|").contains("length()"));
		assertTrue(complete(dynamicParser, "device.read().len|").contains("length()"));
	}

	/*
	 * Completion
	 */
	@Test
	public void testCompletion() throws ParseException {
		CodeParser parser = createCodeParser(ParserSettingsBuilder.create());
		assertTrue(complete(parser, "for (var channel : channels) { if (channel.get|").contains("getName()"));
		assertTrue(complete(parser, "channels.stream().filter(c -> c.get|").contains("getName()"));
		assertTrue(complete(parser, "channels.foo(); channels.get(0).get|").contains("getName()"));
		assertEquals("getMean()", complete(parser, "double mean = channels.get(0).|").get(0));
		assertEquals("getName()", complete(parser, "String name = channels.get(0).|").get(0));
		assertThrows(SemanticException.class, () -> complete(parser, "chanels.get(0).get|"));
	}

	/*
	 * Compiled texts
	 */
	@Test
	public void testCompile() throws ParseException {
		CompiledExpression compiled = createCodeParser(ParserSettingsBuilder.create()).compile(SCRIPT);
		assertEquals(2, compiled.evaluate());
		assertEquals(1, compiled.evaluate(null, createVariables(Arrays.asList(new Channel("A7"), new Channel("C1")))));
	}

	/*
	 * Helpers
	 */
	private static void assertErrors(String script, String... messages) {
		SemanticException e = assertThrows(SemanticException.class, () -> createCodeParser(ParserSettingsBuilder.create()).evaluate(script), script);
		assertEquals(Arrays.asList(messages), e.getErrors().stream().map(Diagnostic::getMessage).collect(Collectors.toList()));
	}

	/**
	 * @param textWithCaret	the caret is {@code |}
	 */
	private static List<String> complete(JavaParser parser, String textWithCaret) throws ParseException {
		int caretPosition = textWithCaret.indexOf('|');
		return parser.getCompletions(textWithCaret.replace("|", ""), caretPosition).stream()
			.sorted(Parsers.COMPLETION_COMPARATOR)
			.map(Object::toString)
			.collect(Collectors.toList());
	}

	private static Variables createVariables(List<Channel> channels) {
		return Variables.create()
			.createVariable("channels", JavaTypes.parameterized(List.class, Channel.class), channels, true)
			.createVariable("rawChannels", List.class, channels, true)
			.createVariable("device", new Device(), true);
	}

	private static Variables createVariables() {
		return createVariables(Arrays.asList(new Channel("A1"), new Channel("B1"), new Channel("A2")));
	}

	private static CodeParser createCodeParser(ParserSettingsBuilder settings) {
		return Parsers.createParserBuilder(settings.build()).variables(createVariables()).createCodeParser();
	}

	private static ExpressionParser createExpressionParser(EvaluationMode mode, ParserSettingsBuilder settings) {
		return Parsers.createParserBuilder(settings.evaluationMode(mode).build()).variables(createVariables()).createExpressionParser();
	}

	public static class Channel
	{
		private final String	name;
		public Channel			next;

		Channel(String name) {
			this.name = name;
		}

		public String getName() {
			return name;
		}

		public double getMean() {
			return 1.5;
		}
	}

	public static class Device
	{
		public Object	lastValue	= "1.5";
		public Channel	channel		= null;

		public Object read() {
			return "1.5";
		}

		public boolean isOpen() {
			return false;
		}
	}
}
