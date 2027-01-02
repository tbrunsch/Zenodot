package dd.kms.zenodot.v2.core;

import dd.kms.zenodot.v2.core.tokens.*;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TokenizerTest
{
	private static final TokenType	QUESTION_MARK	= new TokenType("?");
	private static final TokenType	SAFE_DOT		= new TokenType("?.");
	private static final TokenType	DOT				= new TokenType(".");
	private static final TokenType	GT				= new TokenType(">");
	private static final TokenType	SHIFT			= new TokenType(">>");
	private static final TokenType	UNSIGNED_SHIFT	= new TokenType(">>>");
	private static final TokenType	IF				= new TokenType("if");

	private static final TokenContext	CONTEXT	= new TokenContext(
		Arrays.asList(TokenRules.whitespace(), TokenRules.lineComment("//"), TokenRules.blockComment("/*", "*/")),
		Arrays.asList(
			StandardTokens.identifiers(),
			StandardTokens.decimalNumbers(),
			StandardTokens.doubleQuotedStrings(),
			TokenRules.fixedText(QUESTION_MARK, "?"),
			TokenRules.fixedText(SAFE_DOT, "?.", Character::isDigit),
			TokenRules.pattern(DOT, "\\.(?![0-9])"),
			TokenRules.fixedText(GT, ">"),
			TokenRules.fixedText(SHIFT, ">>"),
			TokenRules.fixedText(UNSIGNED_SHIFT, ">>>"),
			TokenRules.fixedText(IF, "if")
		)
	);

	@Test
	void testLongestMatch() {
		assertEquals(Arrays.asList(UNSIGNED_SHIFT, GT), types("a >>>> b", 1, 2));
		assertEquals(Arrays.asList(SHIFT), types("a >> b", 1, 1));
	}

	@Test
	void testFixedTextWinsOverIdentifierOfSameLength() {
		assertEquals(Arrays.asList(IF), types("if", 0, 1));
		assertEquals(Arrays.asList(StandardTokens.IDENTIFIER), types("iffy", 0, 1));
	}

	/**
	 * As for parselets, what has been registered last comes first
	 */
	@Test
	void testLastRuleWins() {
		TokenType unit = new TokenType("unit");
		TokenContext context = new TokenContext(Arrays.asList(), Arrays.asList(StandardTokens.identifiers(), TokenRules.pattern(unit, "km|m")));
		assertEquals(unit, Tokenizer.readToken("km", 0, context).getType());
		assertEquals(StandardTokens.IDENTIFIER, Tokenizer.readToken("kmh", 0, context).getType());
	}

	@Test
	void testLookahead() {
		// "b?.c" uses the safe navigation operator
		assertEquals(Arrays.asList(StandardTokens.IDENTIFIER, SAFE_DOT, StandardTokens.IDENTIFIER), types("b?.c", 0, 3));
		// "b?.5" is "b ? .5", so "?." must not match
		List<TokenType> types = types("b?.5", 0, 3);
		assertEquals(QUESTION_MARK, types.get(1));
	}

	@Test
	void testDecimalNumbers() {
		for (String number : Arrays.asList("42", "3.14", ".5", "5.", "1e3", "1.5E-3", ".5e+3", "5.e3")) {
			Token token = Tokenizer.readToken(number + " + 1", 0, CONTEXT);
			assertEquals(StandardTokens.DECIMAL_NUMBER, token.getType(), number);
			assertEquals(number, token.getText());
			Double.parseDouble(token.getText());
		}
		// an exponent needs digits
		for (String text : Arrays.asList("2e", "2e+", "2em")) {
			assertEquals("2", Tokenizer.readToken(text, 0, CONTEXT).getText(), text);
		}
		assertEquals(Arrays.asList(StandardTokens.IDENTIFIER), types("e3", 0, 1));
	}

	@Test
	void testTriviaAreSkipped() {
		assertEquals(Arrays.asList(StandardTokens.IDENTIFIER, StandardTokens.IDENTIFIER, TokenType.END_OF_TEXT),
			types("a /* comment */ // line\n b ", 0, 3));
	}

	@Test
	void testUnterminatedString() {
		Token token = Tokenizer.readToken("\"abc", 0, CONTEXT);
		assertEquals(StandardTokens.STRING, token.getType());
		assertNotNull(token.getError());
		assertTrue(token.isIncomplete());
		assertEquals(4, token.getEnd());
	}

	/**
	 * The escape character does not continue a literal in the next line
	 */
	@Test
	void testEscapeCharacterAtLineEnd() {
		for (String lineEnd : Arrays.asList("\n", "\r\n")) {
			Token token = Tokenizer.readToken("\"abc\\" + lineEnd + "x\"", 0, CONTEXT);
			assertEquals("\"abc\\", token.getText());
			assertNotNull(token.getError());
			assertFalse(token.isIncomplete());
		}
		assertEquals("\"a\\\"b\"", Tokenizer.readToken("\"a\\\"b\" c", 0, CONTEXT).getText());
		assertTrue(Tokenizer.readToken("\"abc\\", 0, CONTEXT).isIncomplete());
	}

	/**
	 * Invisible characters do not belong to a name or keyword, but to the range of the token
	 */
	@Test
	void testIgnorableCharacters() {
		for (char c : new char[]{ '\0', '\u200b', '\ufeff' }) {
			for (String name : Arrays.asList("name", "if")) {
				String text = name.charAt(0) + "" + c + name.substring(1) + c;
				Token token = Tokenizer.readToken(text + " x", 0, CONTEXT);
				assertEquals(name, token.getText());
				assertEquals(text.length(), token.getEnd());
				assertEquals(Tokenizer.readToken(name, 0, CONTEXT).getType(), token.getType());
			}
			assertEquals(TokenType.UNKNOWN, Tokenizer.readToken(c + "name", 0, CONTEXT).getType());
		}
	}

	@Test
	void testUnknownCharacter() {
		Token token = Tokenizer.readToken("#", 0, CONTEXT);
		assertEquals(TokenType.UNKNOWN, token.getType());
		assertNotNull(token.getError());
	}

	private static List<TokenType> types(String text, int skipTokens, int numTokens) {
		List<TokenType> types = new ArrayList<>();
		int position = 0;
		for (int i = 0; i < skipTokens + numTokens; i++) {
			position = Tokenizer.skipTrivia(text, position, CONTEXT, new ArrayList<>());
			Token token = Tokenizer.readToken(text, position, CONTEXT);
			if (i >= skipTokens) {
				types.add(token.getType());
			}
			position = token.getEnd();
		}
		return types;
	}
}
