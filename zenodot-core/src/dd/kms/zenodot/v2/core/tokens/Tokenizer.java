package dd.kms.zenodot.v2.core.tokens;

import java.util.List;

/**
 * Reads single tokens on demand. There is no token list created in advance: The parser asks for the next
 * token at its current position in its current {@link TokenContext}.
 */
public final class Tokenizer
{
	/**
	 * Skips whitespace and comments starting at {@code position} and returns the position after them.
	 * Faulty trivia (e.g. an unterminated block comment) are added to {@code faultyTrivia}.
	 */
	public static int skipTrivia(CharSequence text, int position, TokenContext context, List<Token> faultyTrivia) {
		boolean skipped = true;
		while (skipped && position < text.length()) {
			skipped = false;
			for (TokenRule rule : context.getTriviaRules()) {
				TokenMatch match = rule.match(text, position);
				if (match == null || match.getEnd() <= position) {
					continue;
				}
				if (match.getError() != null) {
					String triviaText = text.subSequence(position, match.getEnd()).toString();
					faultyTrivia.add(new Token(TokenRules.TRIVIA, triviaText, position, match.getEnd(), match.getError(), match.isIncomplete()));
				}
				position = match.getEnd();
				skipped = true;
				break;
			}
		}
		return position;
	}

	/**
	 * Reads the token at {@code position}. Trivia are not skipped. If no rule matches, then the token has
	 * the type {@link TokenType#UNKNOWN} and covers one character.
	 */
	public static Token readToken(CharSequence text, int position, TokenContext context) {
		if (position >= text.length()) {
			return new Token(TokenType.END_OF_TEXT, "", text.length(), text.length(), null, false);
		}
		TokenRule bestRule = null;
		TokenMatch bestMatch = null;
		for (TokenRule rule : context.getTokenRules()) {
			TokenMatch match = rule.match(text, position);
			if (match == null || match.getEnd() <= position) {
				continue;
			}
			if (bestMatch == null
				|| match.getEnd() > bestMatch.getEnd()
				|| match.getEnd() == bestMatch.getEnd() && (rule.isFixedText() || !bestRule.isFixedText())) {
				bestRule = rule;
				bestMatch = match;
			}
		}
		if (bestMatch == null) {
			String character = text.subSequence(position, position + 1).toString();
			return new Token(TokenType.UNKNOWN, character, position, position + 1, "Unexpected character '" + character + "'", false);
		}
		int end = bestMatch.getEnd();
		String tokenText = bestRule.getTokenText(text.subSequence(position, end).toString());
		return new Token(bestRule.getType(), tokenText, position, end, bestMatch.getError(), bestMatch.isIncomplete());
	}
}
