package dd.kms.zenodot.tests.tokenstream;

import dd.kms.zenodot.v2.core.tokens.Token;
import dd.kms.zenodot.v2.core.tokens.TokenContext;
import dd.kms.zenodot.v2.core.tokens.TokenType;
import dd.kms.zenodot.v2.core.tokens.Tokenizer;
import dd.kms.zenodot.v2.java.syntax.JavaGrammar;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Replaces the tests of the old {@code TokenStream}. The v2 tokenizer does not read tokens with an
 * expectation and does not create completion information; this is now the task of the parser and of the
 * completion providers. What remains to test is that sequences of tokens with varying whitespace are split
 * correctly.
 */
public class JavaTokenizerTest
{
	private static final TokenContext	TOKEN_CONTEXT	= JavaGrammar.create().getTokenContext();

	public static List<List<TokenDescription>> getTokenDescriptions() {
		List<List<TokenDescription>> tokenDescriptions = new ArrayList<>();
		for (int length = 1; length <= 4; length++) {
			tokenDescriptions.addAll(createTokenDescriptionLists(length));
		}
		return tokenDescriptions;
	}

	private static List<List<TokenDescription>> createTokenDescriptionLists(int length) {
		if (length == 0) {
			List<List<TokenDescription>> lists = new ArrayList<>();
			lists.add(new ArrayList<>());
			return lists;
		}
		List<List<TokenDescription>> shorterLists = createTokenDescriptionLists(length-1);
		List<List<TokenDescription>> lists = new ArrayList<>();
		List<TokenDescription> tokenDescriptions;
		int minNumSpacesBefore = length == 1 ? 0 : 1;
		for (List<TokenDescription> shorterTokenDescriptions : shorterLists) {
			for (int numSpacesBefore : new int[]{ minNumSpacesBefore, 3 }) {
				tokenDescriptions = new ArrayList<>(shorterTokenDescriptions);
				tokenDescriptions.add(new CharacterTokenDescription('(', numSpacesBefore));
				lists.add(tokenDescriptions);
				tokenDescriptions = new ArrayList<>(shorterTokenDescriptions);
				tokenDescriptions.add(new IdentifierTokenDescription("identifier", numSpacesBefore));
				lists.add(tokenDescriptions);
			}
		}
		return lists;
	}

	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("getTokenDescriptions")
	public void testReadTokens(List<TokenDescription> tokenDescriptions) {
		String expression = tokenDescriptions.stream().map(TokenDescription::toString).collect(Collectors.joining());
		int position = 0;
		int expectedStart = 0;
		for (TokenDescription tokenDescription : tokenDescriptions) {
			expectedStart += tokenDescription.getNumSpacesBefore();
			position = Tokenizer.skipTrivia(expression, position, TOKEN_CONTEXT, new ArrayList<>());
			Token token = Tokenizer.readToken(expression, position, TOKEN_CONTEXT);
			assertEquals(tokenDescription.getTokenText(), token.getText(), "Deviating token texts in '" + expression + "'");
			assertEquals(expectedStart, token.getStart(), "Deviating token positions in '" + expression + "'");
			position = token.getEnd();
			expectedStart = position;
		}
		position = Tokenizer.skipTrivia(expression, position, TOKEN_CONTEXT, new ArrayList<>());
		assertEquals(TokenType.END_OF_TEXT, Tokenizer.readToken(expression, position, TOKEN_CONTEXT).getType());
	}

	public static List<String> getExpressionSuffixes() {
		List<String> suffixes = new ArrayList<>();
		suffixes.add("");
		suffixes.add(".");
		suffixes.add("[");
		suffixes.add("(");
		return suffixes;
	}

	/**
	 * Replaces the old {@code TokenStreamCharacterTest}
	 */
	@ParameterizedTest(name = "field{0}")
	@MethodSource("getExpressionSuffixes")
	public void testCharacterAfterIdentifier(String expressionSuffix) {
		String expression = "field" + expressionSuffix;
		Token identifier = Tokenizer.readToken(expression, 0, TOKEN_CONTEXT);
		assertEquals("field", identifier.getText());
		Token tail = Tokenizer.readToken(expression, identifier.getEnd(), TOKEN_CONTEXT);
		if (expressionSuffix.isEmpty()) {
			assertEquals(TokenType.END_OF_TEXT, tail.getType());
		} else {
			assertEquals(expressionSuffix, tail.getText());
		}
	}
}
