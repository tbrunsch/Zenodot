package dd.kms.zenodot.v2.core;

import dd.kms.zenodot.v2.core.grammar.Grammar;
import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.operators.BinaryOperationNode;
import dd.kms.zenodot.v2.core.operators.OperatorParselets;
import dd.kms.zenodot.v2.core.parselets.LiteralNode;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.core.parselets.Parselets;
import dd.kms.zenodot.v2.core.parser.ParseResult;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.StandardTokens;
import dd.kms.zenodot.v2.core.tokens.TokenRules;
import dd.kms.zenodot.v2.core.tokens.TokenType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Parselets that return {@code null} for text they are not meant for, and keywords that remain names elsewhere
 */
class DecliningParseletTest
{
	private static GrammarBuilder grammarBuilder() {
		return Grammar.builder()
			.trivia(TokenRules.whitespace())
			.tokens(StandardTokens.identifiers(), StandardTokens.decimalNumbers())
			.prefix(StandardTokens.IDENTIFIER, Parselets.name())
			.prefix(StandardTokens.DECIMAL_NUMBER, Parselets.literal(Double::parseDouble))
			.infix("+", 10, OperatorParselets.binary())
			.infix("=", 5, OperatorParselets.binary())
			.defaultStatement(Parselets.expressionStatement(";"));
	}

	/**
	 * {@code set x 5;} is a statement, but {@code set} remains a name
	 */
	@Test
	void testContextualStatement() {
		GrammarBuilder builder = grammarBuilder();
		TokenType set = builder.contextualKeyword("set");
		Grammar grammar = builder.statement(set, parser -> {
			int start = parser.next().getStart();
			if (!parser.isAt(StandardTokens.IDENTIFIER)) {
				// must not remain
				parser.reportError(start, start, "no identifier");
				return null;
			}
			Node name = parser.parseExpression();
			Node value = parser.parseExpression();
			parser.expect(";");
			return new BinaryOperationNode(start, parser.getPosition(), "set", name, value);
		}).build();
		ParseResult result = Parser.parseStatements(grammar, "set x 5; set = 1; x + set; set;");
		assertFalse(result.hasSyntaxErrors(), () -> result.getSyntaxErrors().toString());
		assertEquals(4, result.getRoot().getChildren().size());
		assertEquals("set", ((BinaryOperationNode) result.getRoot().getChildren().get(0)).getOperator());
	}

	/**
	 * {@code twice 5} is an expression, {@code 5 percent} an operator
	 */
	@Test
	void testContextualOperators() {
		GrammarBuilder builder = grammarBuilder();
		builder.prefix(builder.contextualKeyword("twice"), (parser, token) -> {
			if (!parser.isAt(StandardTokens.DECIMAL_NUMBER)) {
				return null;
			}
			Node operand = parser.parseExpression(100);
			return new BinaryOperationNode(token.getStart(), operand.getEnd(), "twice", operand, operand);
		});
		builder.infix(builder.contextualKeyword("percent"), 50, (parser, left, token, bindingPower) ->
			new BinaryOperationNode(left.getStart(), token.getEnd(), "percent", left, left));
		Grammar grammar = builder.build();
		for (String text : new String[]{ "twice 5 + twice", "percent + twice 3", "5 percent + 1", "1 + percent percent" }) {
			ParseResult result = Parser.parseExpression(grammar, text);
			assertFalse(result.hasSyntaxErrors(), () -> text + ": " + result.getSyntaxErrors());
			assertEquals("+", ((BinaryOperationNode) result.getRoot()).getOperator());
		}
		// still being typed
		assertTrue(Parser.parseExpression(grammar, "5 perc").getSyntaxErrors().get(0).isIncomplete());
	}

	/**
	 * A second parselet for a token adds a case to the first one
	 */
	@Test
	void testParseletForSameToken() {
		Grammar grammar = grammarBuilder()
			.prefix(StandardTokens.IDENTIFIER, (parser, token) -> token.getText().equals("pi") ? new LiteralNode(token.getStart(), token.getEnd(), token.getText(), Math.PI) : null)
			.infix("+", 10, (parser, left, token, bindingPower) -> parser.accept("+") ? new BinaryOperationNode(left.getStart(), token.getEnd(), "++", left, left) : null)
			.build();
		BinaryOperationNode sum = (BinaryOperationNode) Parser.parseExpression(grammar, "pi + x").getRoot();
		assertInstanceOf(LiteralNode.class, sum.getLeft());
		assertInstanceOf(NameNode.class, sum.getRight());
		assertEquals("++", ((BinaryOperationNode) Parser.parseExpression(grammar, "x + +").getRoot()).getOperator());
	}

	/**
	 * An infix parselet that declines ends the expression. The parser must not try it again and again.
	 */
	@Test
	void testDecliningInfixParselet() {
		Grammar grammar = grammarBuilder().infix("!", 20, (parser, left, token, bindingPower) -> null).build();
		ParseResult result = Parser.parseExpression(grammar, "x !");
		assertInstanceOf(NameNode.class, result.getRoot());
		assertEquals(1, result.getSyntaxErrors().size());
	}
}
