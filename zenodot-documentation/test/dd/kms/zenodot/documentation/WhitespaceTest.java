package dd.kms.zenodot.documentation;

import dd.kms.zenodot.v2.core.grammar.Grammar;
import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.core.nodes.SequenceNode;
import dd.kms.zenodot.v2.core.operators.OperatorParselets;
import dd.kms.zenodot.v2.core.parselets.Parselets;
import dd.kms.zenodot.v2.core.parser.ParseResult;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.StandardTokens;
import dd.kms.zenodot.v2.core.tokens.TokenRules;
import dd.kms.zenodot.v2.java.syntax.JavaGrammar;
import dd.kms.zenodot.v2.java.syntax.JavaTokens;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What {@code docs/Introduction.md} says about syntax that depends on whitespace
 */
public class WhitespaceTest
{
	/**
	 * If line breaks are no trivia, they can be tokens that end a statement
	 */
	@Test
	public void testLineBreakEndsStatement() {
		Grammar grammar = Grammar.builder()
			.trivia(TokenRules.pattern(TokenRules.TRIVIA, "[ \\t]+"))
			.tokens(StandardTokens.decimalNumbers())
			.prefix(StandardTokens.DECIMAL_NUMBER, Parselets.literal(Double::parseDouble))
			.infix("+", 10, OperatorParselets.binary())
			.defaultStatement(Parselets.expressionStatement("\n"))
			.build();
		ParseResult parseResult = Parser.parseStatements(grammar, "1 + 2\n3 + 4\n");
		assertEquals(Collections.emptyList(), parseResult.getSyntaxErrors());
		assertEquals(2, parseResult.getRoot().getChildren().size());
		assertTrue(Parser.parseStatements(grammar, "1 + 2 3 + 4\n").hasSyntaxErrors());
	}

	/**
	 * An extension of Java that accepts {@code 5km}, but not {@code 5 km}
	 */
	@Test
	public void testUnitWithoutWhitespace() {
		GrammarBuilder builder = JavaGrammar.builder();
		builder.infix(JavaTokens.IDENTIFIER, JavaGrammar.POSTFIX, (parser, left, unit, bindingPower) ->
			left.getEnd() == unit.getStart() ? new SequenceNode(left.getStart(), unit.getEnd(), Collections.singletonList(left)) : null);
		Grammar grammar = builder.build();
		assertFalse(Parser.parseExpression(grammar, "5km + 1").hasSyntaxErrors());
		assertTrue(Parser.parseExpression(grammar, "5 km + 1").hasSyntaxErrors());
	}
}
