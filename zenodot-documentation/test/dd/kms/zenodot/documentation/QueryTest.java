package dd.kms.zenodot.documentation;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.grammar.Grammar;
import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.nodes.Nodes;
import dd.kms.zenodot.v2.core.operators.OperatorParselets;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.core.parselets.Parselets;
import dd.kms.zenodot.v2.core.parser.Diagnostic;
import dd.kms.zenodot.v2.core.parser.ParseResult;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.StandardTokens;
import dd.kms.zenodot.v2.core.tokens.Token;
import dd.kms.zenodot.v2.core.tokens.TokenRules;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The query of {@code docs/Introduction.md}: a statement that does not look like Java. The core has no parselet for it.
 */
public class QueryTest
{
	private static Grammar createGrammar() {
		GrammarBuilder builder = Grammar.builder()
			.trivia(TokenRules.whitespace())
			.tokens(StandardTokens.decimalNumbers(), StandardTokens.identifiers())
			.prefix(StandardTokens.DECIMAL_NUMBER, Parselets.literal(Double::parseDouble))
			.prefix(StandardTokens.IDENTIFIER, Parselets.name())
			.infix(">", 5, OperatorParselets.binary())
			.statement("select", QueryTest::parseSelect);
		builder.symbol("from");
		builder.symbol("where");
		return builder.build();
	}

	@Test
	public void testOwnStatement() {
		Grammar grammar = createGrammar();
		String text = "select name from channels where rate > 100";
		ParseResult parseResult = Parser.parseStatements(grammar, text);
		assertEquals(Collections.emptyList(), parseResult.getSyntaxErrors());
		assertEquals(String.join("\n",
			"SequenceNode 'select name from channels where rate > 100'",
			"  SelectNode 'select name from channels where rate > 100'",
			"    NameNode 'name'",
			"    NameNode 'channels'",
			"    BinaryOperationNode 'rate > 100'",
			"      NameNode 'rate'",
			"      LiteralNode '100'"), Nodes.describe(parseResult.getRoot(), text).trim());

		assertFalse(Parser.parseStatements(grammar, "select name from channels").hasSyntaxErrors());
		assertTrue(Parser.parseStatements(grammar, "select name").hasSyntaxErrors());
		assertTrue(Parser.parseStatements(grammar, "name").hasSyntaxErrors());
	}

	/**
	 * A column is a name, not any expression. The rest of the query is parsed despite the error.
	 */
	@Test
	public void testWrongColumn() {
		assertWrongColumn("select name > 200 from channels where rate > 100", "Expected 'from', but found '>'");
		assertWrongColumn("select 5 from channels where rate > 100", "Expected a column name or 'from', but found '5'");
	}

	private static void assertWrongColumn(String text, String expectedMessage) {
		ParseResult parseResult = Parser.parseStatements(createGrammar(), text);
		assertEquals(Collections.singletonList(expectedMessage),
			parseResult.getSyntaxErrors().stream().map(Diagnostic::getMessage).collect(Collectors.toList()));
		List<? extends Node> statements = parseResult.getRoot().getChildren();
		assertEquals(1, statements.size());
		SelectNode select = (SelectNode) statements.get(0);
		assertEquals("channels", Nodes.getText(select.source, text));
		assertEquals("rate > 100", Nodes.getText(select.condition, text));
	}

	private static Node parseSelect(Parser parser) {
		Token select = parser.next();
		Node result = parseName(parser, "a column name");
		parser.skipTo("from");
		parser.expect("from");
		Node source = parseName(parser, "a table name");
		Node condition = parser.accept("where")
			? parser.parseExpression()
			: null;
		return new SelectNode(select.getStart(), parser.getPosition(), result, source, condition);
	}

	private static Node parseName(Parser parser, String description) {
		Token name = parser.expect(StandardTokens.IDENTIFIER, description);
		return new NameNode(name.getStart(), name.getEnd(), name.getText());
	}

	private static final class SelectNode extends AbstractNode
	{
		private final Node	result;
		private final Node	source;
		@Nullable
		private final Node	condition;

		SelectNode(int start, int end, Node result, Node source, @Nullable Node condition) {
			super(start, end);
			this.result = result;
			this.source = source;
			this.condition = condition;
		}

		@Override
		public List<Node> getChildren() {
			return condition == null ? Arrays.asList(result, source) : Arrays.asList(result, source, condition);
		}
	}
}
