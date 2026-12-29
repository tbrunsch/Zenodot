package dd.kms.zenodot.v2.core;

import dd.kms.zenodot.v2.core.grammar.Grammar;
import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.core.parselets.Parselets;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.StandardTokens;
import dd.kms.zenodot.v2.core.tokens.Token;
import dd.kms.zenodot.v2.core.tokens.TokenRules;
import dd.kms.zenodot.v2.core.tokens.TokenType;
import dd.kms.zenodot.v2.core.tokens.Tokenizer;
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

	/**
	 * A parselet registered for the text instead of the token type would reserve the word, and {@code print} would no longer be a name
	 */
	@Test
	void testContextualKeywordIsNotReserved() {
		GrammarBuilder builder = grammarBuilder();
		TokenType print = builder.contextualKeyword("print");
		IllegalStateException exception = assertThrows(IllegalStateException.class, () -> builder.prefix("print", (parser, token) -> null));
		assertTrue(exception.getMessage().contains("contextualKeyword(\"print\")"), exception.getMessage());

		// the failed call has not changed anything
		builder.prefix(print, (parser, token) -> null);
		assertFalse(Parser.parseExpression(builder.build(), "print").hasSyntaxErrors());
	}

	/**
	 * A word that is already reserved remains reserved
	 */
	@Test
	void testReservedWordAsContextualKeyword() {
		GrammarBuilder builder = grammarBuilder();
		TokenType print = builder.symbol("print");
		assertSame(print, builder.contextualKeyword("print"));
		assertSame(print, builder.symbol("print"));
		assertSame(print, readToken(builder, "print"));
	}

	/**
	 * Two extensions can register the same symbol with different conditions
	 */
	@Test
	void testSymbolWithSeveralConditions() {
		GrammarBuilder builder = grammarBuilder();
		TokenType symbol = builder.symbol("?.");
		assertSame(symbol, readToken(builder, "?.5"));

		builder.symbol("?.", Character::isDigit);
		assertNotSame(symbol, readToken(builder, "?.5"));
		assertSame(symbol, readToken(builder, "?.x"));

		// an extension of the finished grammar
		Grammar grammar = builder.build();
		GrammarBuilder extension = grammar.toBuilder();
		extension.symbol("?.", c -> c == 'x');
		extension.symbol("?.");
		assertNotSame(symbol, readToken(extension, "?.5"));
		assertNotSame(symbol, readToken(extension, "?.x"));
		assertSame(symbol, readToken(extension, "?.y"));
		assertSame(symbol, readToken(grammar.toBuilder(), "?.x"));
	}

	private static TokenType readToken(GrammarBuilder builder, String text) {
		return Tokenizer.readToken(text, 0, builder.build().getTokenContext()).getType();
	}
}
