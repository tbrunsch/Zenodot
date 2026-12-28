package dd.kms.zenodot.v2.core;

import dd.kms.zenodot.v2.core.grammar.Grammar;
import dd.kms.zenodot.v2.core.nodes.ErrorNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.nodes.Nodes;
import dd.kms.zenodot.v2.core.nodes.SequenceNode;
import dd.kms.zenodot.v2.core.operators.BinaryOperationNode;
import dd.kms.zenodot.v2.core.operators.OperatorParselets;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.core.parselets.Parselets;
import dd.kms.zenodot.v2.core.parser.Diagnostic;
import dd.kms.zenodot.v2.core.parser.Diagnostics;
import dd.kms.zenodot.v2.core.parser.ParseResult;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.StandardTokens;
import dd.kms.zenodot.v2.core.tokens.TokenRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class ErrorRecoveryTest
{
	private static final Grammar	GRAMMAR	= Grammar.builder()
		.trivia(TokenRules.whitespace())
		.tokens(StandardTokens.identifiers(), StandardTokens.decimalNumbers())
		.prefix(StandardTokens.IDENTIFIER, Parselets.name())
		.prefix(StandardTokens.DECIMAL_NUMBER, Parselets.literal(Double::parseDouble))
		.prefix("(", Parselets.parentheses(")"))
		.infix("+", 10, OperatorParselets.binary())
		.infix("(", 50, Parselets.callInfix(",", ")"))
		.defaultStatement(Parselets.expressionStatement(";"))
		.build();

	@Test
	void testMissingOperandYieldsPartialTree() {
		ParseResult result = Parser.parseExpression(GRAMMAR, "a + ");
		assertTrue(result.hasSyntaxErrors());
		BinaryOperationNode root = (BinaryOperationNode) result.getRoot();
		assertTrue(root.getRight() instanceof ErrorNode);
		Diagnostic error = result.getSyntaxErrors().get(0);
		assertTrue(error.isIncomplete(), "An error at the end of the text is incomplete");
	}

	@Test
	void testParsingContinuesAfterError() {
		ParseResult result = Parser.parseStatements(GRAMMAR, "a + ; b + c;");
		SequenceNode root = (SequenceNode) result.getRoot();
		assertEquals(2, root.getStatements().size());
		assertEquals(1, result.getSyntaxErrors().size());
	}

	@Test
	void testUnexpectedTokenIsSkipped() {
		ParseResult result = Parser.parseStatements(GRAMMAR, ") a;");
		SequenceNode root = (SequenceNode) result.getRoot();
		assertTrue(result.hasSyntaxErrors());
		Node lastStatement = root.getStatements().get(root.getStatements().size() - 1);
		assertTrue(Nodes.getText(lastStatement, result.getText()).contains("a"));
	}

	/**
	 * A wrong token in brackets does not affect the text after them. Nested brackets are skipped as a whole.
	 */
	@Test
	void testSkipToClosingBracket() {
		for (String text : new String[]{ "f(a b); c;", "f(a b, d); c;", "f(a (b) d); c;", "(a b) + d; c;" }) {
			ParseResult result = Parser.parseStatements(GRAMMAR, text);
			assertEquals(1, result.getSyntaxErrors().size(), text);
			assertTrue(result.getSyntaxErrors().get(0).getMessage().contains("')', but found"), text);
			assertEquals(2, result.getRoot().getChildren().size(), text);
		}
	}

	/**
	 * {@code skipTo} does nothing if the symbol is missing
	 */
	@Test
	void testSkipToStops() {
		assertSkipped("a b )", ")", 4);
		assertSkipped("a ( ) )", ")", 6);
		assertSkipped("a", "a", 0);
		assertNotSkipped("a b", ")");
		assertNotSkipped("a ; )", ")", ";");
		assertNotSkipped("a ) ;", ";");
		assertNotSkipped("a ( )", ")");
		assertSkipped("a ( ; ) )", ")", 8, ";");
	}

	@Test
	void testContinueList() {
		assertList("a, d)", "[a, d]");
		assertList("a b, d)", "[a, d]", "Expected ',' or ')', but found 'b'");
		assertList("a b)", "[a]", "Expected ',' or ')', but found 'b'");
		assertList("a b (c, c), d)", "[a, d]", "Expected ',' or ')', but found 'b'");
		// the separator may belong to something else if the closing bracket is missing
		assertList("a b c, d;", "[a]", "Expected ',' or ')', but found 'b'");
		assertList("a", "[a]", "Expected ',' or ')'");
	}

	private static void assertList(String text, String expectedElements, String... expectedErrors) {
		Parser parser = new Parser(GRAMMAR, text);
		List<String> elements = new ArrayList<>();
		do {
			elements.add(parser.expect(StandardTokens.IDENTIFIER, "a name").getText());
		} while (parser.continueList(",", ")", ";"));
		assertEquals(expectedElements, elements.toString(), text);
		assertEquals(Arrays.asList(expectedErrors), parser.getErrors().stream().map(Diagnostic::getMessage).collect(Collectors.toList()), text);
	}

	/**
	 * {@code skipTo} does not report a missing symbol, {@code expectOrSkipTo} does
	 */
	@Test
	void testOptionalAndRequiredSymbol() {
		Parser parser = new Parser(GRAMMAR, "a;");
		parser.skipTo(")");
		assertFalse(parser.hasErrors());
		parser.expectOrSkipTo(")");
		assertTrue(parser.hasErrors());
		assertEquals(0, parser.getPosition());

		parser = new Parser(GRAMMAR, "a ) b");
		assertEquals(")", parser.expectOrSkipTo(")").getText());
		assertEquals("b", parser.peek().getText());
	}

	private static void assertSkipped(String text, String symbol, int expectedStart, String... stopSymbols) {
		Parser parser = new Parser(GRAMMAR, text);
		parser.skipTo(symbol, stopSymbols);
		assertEquals(expectedStart, parser.peek().getStart(), text);
		assertEquals(expectedStart > 0, parser.hasErrors(), text);
	}

	private static void assertNotSkipped(String text, String symbol, String... stopSymbols) {
		Parser parser = new Parser(GRAMMAR, text);
		parser.skipTo(symbol, stopSymbols);
		assertEquals(0, parser.getPosition(), text);
		assertFalse(parser.hasErrors(), text);
	}

	@Test
	void testOnlyFirstOfSeveralSkippedTokensIsReported() {
		ParseResult result = Parser.parseStatements(GRAMMAR, ") ) , a; ) b;");
		assertEquals(Arrays.asList(0, 9), result.getSyntaxErrors().stream().map(Diagnostic::getStart).collect(Collectors.toList()));
	}

	/**
	 * A language may only have statements with a keyword and thus no default statement
	 */
	@Test
	void testUnknownStatementWithoutDefaultStatement() {
		Grammar grammar = Grammar.builder()
			.trivia(TokenRules.whitespace())
			.tokens(StandardTokens.identifiers())
			.prefix(StandardTokens.IDENTIFIER, Parselets.name())
			.statement("select", parser -> {
				parser.next();
				return parser.parseExpression();
			})
			.statement("repeat", parser -> {
				parser.next();
				return parser.parseStatement();
			})
			.build();

		ParseResult result = Parser.parseStatements(grammar, "select a b select c");
		assertEquals(1, result.getSyntaxErrors().size());
		Diagnostic error = result.getSyntaxErrors().get(0);
		assertEquals("Expected a statement, but found 'b'", error.getMessage());
		assertEquals(9, error.getStart());
		List<? extends Node> statements = result.getRoot().getChildren();
		assertEquals("c", ((NameNode) statements.get(statements.size() - 1)).getName());

		// a nested statement is missing at the end of the text
		result = Parser.parseStatements(grammar, "repeat ");
		assertEquals(1, result.getSyntaxErrors().size());
		assertTrue(result.getSyntaxErrors().get(0).isIncomplete());

		// completion at the start of a statement
		result = Parser.parseStatements(grammar, "", 0);
		assertTrue(result.getRoot().getChildren().get(0) instanceof ErrorNode);
	}

	@Test
	void testPathAtCaret() {
		String text = "f(a, b";
		ParseResult result = Parser.parseExpression(GRAMMAR, text);
		List<Node> path = Nodes.getPathAt(result.getRoot(), text.length());
		Node innermost = path.get(path.size() - 1);
		assertTrue(innermost instanceof NameNode);
		assertEquals("b", ((NameNode) innermost).getName());
	}

	@Test
	void testLeftmostErrorIsReported() {
		Diagnostic syntaxError = Diagnostic.syntaxError(5, 6, "syntax", false);
		Diagnostic semanticError = Diagnostic.semanticError(2, 3, "semantic");
		assertSame(semanticError, Diagnostics.selectReported(Arrays.asList(syntaxError, semanticError)));
	}

	@Test
	void testSemanticErrorWinsAtSamePosition() {
		Diagnostic syntaxError = Diagnostic.syntaxError(2, 6, "syntax", false);
		Diagnostic semanticError = Diagnostic.semanticError(2, 3, "semantic");
		assertSame(semanticError, Diagnostics.selectReported(Arrays.asList(syntaxError, semanticError)));
	}
}
