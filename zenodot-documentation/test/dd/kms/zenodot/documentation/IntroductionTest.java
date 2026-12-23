package dd.kms.zenodot.documentation;

import dd.kms.zenodot.v2.core.eval.Evaluator;
import dd.kms.zenodot.v2.core.eval.Scope;
import dd.kms.zenodot.v2.core.grammar.Grammar;
import dd.kms.zenodot.v2.core.nodes.Nodes;
import dd.kms.zenodot.v2.core.operators.BinaryOperationNode;
import dd.kms.zenodot.v2.core.operators.NumericOperations;
import dd.kms.zenodot.v2.core.operators.OperatorParselets;
import dd.kms.zenodot.v2.core.parselets.LiteralNode;
import dd.kms.zenodot.v2.core.parselets.Parselets;
import dd.kms.zenodot.v2.core.parser.Diagnostic;
import dd.kms.zenodot.v2.core.parser.ParseResult;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.StandardTokens;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExecutionAbortedException;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.syntax.JavaGrammar;
import dd.kms.zenodot.v2.java.types.JavaTypes;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The examples of {@code docs/Introduction.md} and what the document says about them
 */
public class IntroductionTest
{
	private static final String	SCRIPT	= String.join("\n",
		"int count = 0;",
		"for (var channel : channels) {",
		"    if (channel.getName().startsWith(\"A\")) { count++; }",
		"}",
		"return count;");

	/**
	 * The calculator, which only needs the core
	 */
	@Test
	public void testCalculator() throws dd.kms.zenodot.v2.core.eval.EvaluationException {
		Grammar grammar = Grammar.builder()
			.trivia(StandardTokens.whitespace())
			.tokens(StandardTokens.decimalNumbers())
			.prefix(StandardTokens.DECIMAL_NUMBER, Parselets.literal(Double::parseDouble))
			.infix("+", 10, OperatorParselets.binary())
			.infix("*", 20, OperatorParselets.binary())
			.build();

		Evaluator<Scope<Object>> evaluator = Evaluator.<Scope<Object>>builder()
			.on(LiteralNode.class, (node, scope, run) -> node.getValue())
			.on(BinaryOperationNode.class, (node, scope, run) -> NumericOperations.arithmetic(node.getOperator(),
				run.evaluate(node.getLeft(), scope), run.evaluate(node.getRight(), scope)))
			.build();

		String text = "1 + 2 * 3";
		ParseResult parseResult = Parser.parseExpression(grammar, text);
		assertEquals(7.0, evaluator.evaluate(parseResult, new Scope<>()));
		assertEquals(String.join("\n",
			"BinaryOperationNode '1 + 2 * 3'",
			"  LiteralNode '1'",
			"  BinaryOperationNode '2 * 3'",
			"    LiteralNode '2'",
			"    LiteralNode '3'"), Nodes.describe(parseResult.getRoot(), text).trim());
	}

	@Test
	public void testTreeOfMethodCall() {
		String text = "channel.getName()";
		assertEquals(String.join("\n",
			"MethodCallNode 'channel.getName()'",
			"  NameNode 'channel'",
			"  NameNode 'getName'"), Nodes.describe(Parser.parseExpression(JavaGrammar.builder().build(), text).getRoot(), text).trim());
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
		assertEquals(6, accesses.size());
		assertTrue(accesses.get(0).endsWith("Channel.getName()"), accesses.get(0));
		assertTrue(accesses.get(1).endsWith("String.startsWith(java.lang.String)"), accesses.get(1));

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
	public void testLimit() {
		CodeParser parser = createParser(ParserSettingsBuilder.create().stepLimit(1000));
		for (String text : new String[]{ "while (true) { }", "while (true) { try { while (true) { } } catch (Throwable t) { } }", "int f(int i) { return i == 0 ? 0 : f(i - 1) + f(i - 1); } return f(30);" }) {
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
