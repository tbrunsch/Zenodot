package dd.kms.zenodot.v2.core;

import dd.kms.zenodot.v2.core.grammar.Grammar;
import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.nodes.SequenceNode;
import dd.kms.zenodot.v2.core.operators.BinaryOperationNode;
import dd.kms.zenodot.v2.core.operators.OperatorParselets;
import dd.kms.zenodot.v2.core.parselets.CallNode;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.core.parselets.ParenthesizedNode;
import dd.kms.zenodot.v2.core.parselets.Parselets;
import dd.kms.zenodot.v2.core.parser.ParseRestriction;
import dd.kms.zenodot.v2.core.parser.ParseResult;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.StandardTokens;
import dd.kms.zenodot.v2.core.tokens.Token;
import dd.kms.zenodot.v2.core.tokens.TokenRules;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A DSL with named values ({@code name: value}) and the statement {@code when condition: result;}, whose condition
 * must not contain a named value: in {@code when a + b: c;}, the name {@code b} followed by {@code :} ends the
 * condition. This is the same conflict as between lambdas and the labels of a Java {@code case}.
 */
class ParseRestrictionTest
{
	private static final ParseRestriction	NO_NAMED_VALUE	= new ParseRestriction("no named value");

	private static final Grammar	GRAMMAR	= createGrammar();

	private static Grammar createGrammar() {
		GrammarBuilder builder = Grammar.builder();
		builder.symbol(":");
		return builder
			.trivia(TokenRules.whitespace())
			.tokens(StandardTokens.identifiers(), StandardTokens.decimalNumbers())
			.prefix(StandardTokens.IDENTIFIER, ParseRestrictionTest::parseName)
			.prefix(StandardTokens.DECIMAL_NUMBER, Parselets.literal(Double::parseDouble))
			.prefix("(", Parselets.parentheses(")"))
			.infix("+", 10, OperatorParselets.binary())
			.infix("(", 50, Parselets.callInfix(",", ")"))
			.statement("when", ParseRestrictionTest::parseWhen)
			.defaultStatement(Parselets.expressionStatement(";"))
			.build();
	}

	private static Node parseName(Parser parser, Token token) {
		NameNode name = new NameNode(token.getStart(), token.getEnd(), token.getText());
		if (!parser.isAt(":") || parser.isRestricted(NO_NAMED_VALUE)) {
			return name;
		}
		parser.next();
		Node value = parser.parseExpression();
		return new BinaryOperationNode(token.getStart(), value.getEnd(), ":", name, value);
	}

	private static Node parseWhen(Parser parser) {
		Token token = parser.next();
		Node condition = parser.parseExpression(NO_NAMED_VALUE);
		parser.expect(":");
		Node result = parser.parseExpression();
		parser.expect(";");
		return new BinaryOperationNode(token.getStart(), parser.getPosition(), "when", condition, result);
	}

	@Test
	void testNamedValueWithoutRestriction() {
		ParseResult result = Parser.parseExpression(GRAMMAR, "x: 1");
		assertFalse(result.hasSyntaxErrors());
		assertEquals(":", ((BinaryOperationNode) result.getRoot()).getOperator());
	}

	@Test
	void testRestrictionHoldsForOperands() {
		BinaryOperationNode when = parseWhen("when a + b: c;");
		BinaryOperationNode condition = (BinaryOperationNode) when.getLeft();
		assertEquals("+", condition.getOperator());
		assertTrue(condition.getRight() instanceof NameNode);
		assertEquals("c", ((NameNode) when.getRight()).getName());
	}

	@Test
	void testRestrictionIsLiftedInNestedExpressions() {
		BinaryOperationNode when = parseWhen("when (x: 1) + f(y: 2): c;");
		BinaryOperationNode condition = (BinaryOperationNode) when.getLeft();
		Node parenthesized = ((ParenthesizedNode) condition.getLeft()).getExpression();
		assertEquals(":", ((BinaryOperationNode) parenthesized).getOperator());
		Node argument = ((CallNode) condition.getRight()).getArguments().get(0);
		assertEquals(":", ((BinaryOperationNode) argument).getOperator());
	}

	@Test
	void testRestrictionEndsWithExpression() {
		BinaryOperationNode when = parseWhen("when a: b: 1;");
		assertTrue(when.getLeft() instanceof NameNode);
		assertEquals(":", ((BinaryOperationNode) when.getRight()).getOperator());
	}

	private static BinaryOperationNode parseWhen(String text) {
		ParseResult result = Parser.parseStatements(GRAMMAR, text);
		assertFalse(result.hasSyntaxErrors(), result.getSyntaxErrors().toString());
		return (BinaryOperationNode) ((SequenceNode) result.getRoot()).getStatements().get(0);
	}
}
