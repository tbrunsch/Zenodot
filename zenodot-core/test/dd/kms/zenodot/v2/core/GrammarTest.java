package dd.kms.zenodot.v2.core;

import dd.kms.zenodot.v2.core.grammar.Grammar;
import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.core.parselets.Parselets;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.StandardTokens;
import dd.kms.zenodot.v2.core.tokens.Token;
import dd.kms.zenodot.v2.core.tokens.TokenRules;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Mistakes when defining a language
 */
class GrammarTest
{
	private static GrammarBuilder grammarBuilder() {
		return Grammar.builder()
			.trivia(TokenRules.whitespace())
			.tokens(StandardTokens.identifiers())
			.prefix(StandardTokens.IDENTIFIER, Parselets.name());
	}

	/**
	 * Parses {@code let x <symbol> y}
	 */
	private static GrammarBuilder grammarBuilder(String symbol) {
		return grammarBuilder().statement("let", parser -> {
			Token let = parser.next();
			parser.parseExpression();
			parser.expect(symbol);
			parser.parseExpression();
			return new NameNode(let.getStart(), parser.getPosition(), "let");
		});
	}

	/**
	 * Without the check, the text would have syntax errors, although it is correct
	 */
	@Test
	void testForgottenSymbol() {
		GrammarBuilder builder = grammarBuilder("->");
		IllegalStateException exception = assertThrows(IllegalStateException.class, () -> Parser.parseStatements(builder.build(), "let x -> y"));
		assertTrue(exception.getMessage().contains("'->'"), exception.getMessage());
		builder.symbol("->");
		assertFalse(Parser.parseStatements(builder.build(), "let x -> y").hasSyntaxErrors());
	}

	/**
	 * A word can be read as a name, so a parselet may ask for it although it is no keyword
	 */
	@Test
	void testUnregisteredWord() {
		assertFalse(Parser.parseStatements(grammarBuilder("be").build(), "let x be y").hasSyntaxErrors());
	}

	@Test
	void testGrammarIsImmutable() {
		Grammar grammar = grammarBuilder("->").build();
		assertThrows(UnsupportedOperationException.class, () -> grammar.getSymbols().clear());
	}

	@Test
	void testForgottenTokenRule() {
		GrammarBuilder builder = Grammar.builder().prefix(StandardTokens.IDENTIFIER, Parselets.name());
		IllegalStateException exception = assertThrows(IllegalStateException.class, builder::build);
		assertTrue(exception.getMessage().contains("identifier"), exception.getMessage());
		builder.tokens(StandardTokens.identifiers()).build();
	}
}
