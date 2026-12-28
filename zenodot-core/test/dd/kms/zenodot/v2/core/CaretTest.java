package dd.kms.zenodot.v2.core;

import dd.kms.zenodot.v2.core.grammar.Grammar;
import dd.kms.zenodot.v2.core.nodes.ErrorNode;
import dd.kms.zenodot.v2.core.nodes.IncompleteOperatorNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.nodes.Nodes;
import dd.kms.zenodot.v2.core.operators.OperatorParselets;
import dd.kms.zenodot.v2.core.parselets.Parselets;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.StandardTokens;
import dd.kms.zenodot.v2.core.tokens.TokenRules;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The parser creates an empty node at the caret if an operand or a statement can be inserted there
 */
class CaretTest
{
	private static final Grammar	GRAMMAR	= Grammar.builder()
		.trivia(TokenRules.whitespace())
		.tokens(StandardTokens.identifiers())
		.prefix(StandardTokens.IDENTIFIER, Parselets.name())
		.prefix("(", Parselets.parentheses(")"))
		.infix("(", 50, Parselets.call(",", ")"))
		.infix("+", 10, OperatorParselets.binary())
		.defaultStatement(Parselets.expressionStatement(";"))
		.build();

	@Test
	void testEmptyNodeAtCaret() {
		for (String text : new String[]{ "|", " |", "f(|)", "f( | )", "f(|, a)", "f(a, |)", "a + |", "(|)", "a + | + b" }) {
			assertTrue(getNodeAtCaret(text, false) instanceof ErrorNode, text);
		}
		for (String text : new String[]{ "|", "a; |", "a; | b;", "a + |;" }) {
			assertTrue(getNodeAtCaret(text, true) instanceof ErrorNode, text);
		}
	}

	@Test
	void testNoEmptyNode() {
		for (String text : new String[]{ "a|", "|a", "f(a |)", "f(a)|", "a | + b", "|(a)" }) {
			assertFalse(getNodeAtCaret(text, false) instanceof ErrorNode, text);
			String textWithoutCaret = text.replace("|", "");
			assertFalse(Parser.parseExpression(GRAMMAR, textWithoutCaret, text.indexOf('|')).hasSyntaxErrors(), text);
		}
	}

	/**
	 * An operator that is still being typed, also if the text continues after the caret
	 */
	@Test
	void testIncompleteOperator() {
		Grammar grammar = GRAMMAR.toBuilder().infix("and", 5, OperatorParselets.binary()).build();
		for (String text : new String[]{ "a an|", "(a an|)", "f(a an|, b)", "a an| b", "a and|", "(a and|)" }) {
			int caretPosition = text.indexOf('|');
			List<Node> path = Nodes.getPathAt(Parser.parseExpression(grammar, text.replace("|", ""), caretPosition).getRoot(), caretPosition);
			assertTrue(path.stream().anyMatch(IncompleteOperatorNode.class::isInstance), text);
		}
		// an operator with both operands is complete
		assertFalse(Parser.parseExpression(grammar, "a and b", 5).hasSyntaxErrors());
	}

	private static Node getNodeAtCaret(String text, boolean statements) {
		int caretPosition = text.indexOf('|');
		String textWithoutCaret = text.replace("|", "");
		Node root = (statements
			? Parser.parseStatements(GRAMMAR, textWithoutCaret, caretPosition)
			: Parser.parseExpression(GRAMMAR, textWithoutCaret, caretPosition)).getRoot();
		List<Node> path = Nodes.getPathAt(root, caretPosition);
		return path.isEmpty() ? root : path.get(path.size() - 1);
	}
}
