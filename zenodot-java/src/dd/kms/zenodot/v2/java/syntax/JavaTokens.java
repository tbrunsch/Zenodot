package dd.kms.zenodot.v2.java.syntax;

import dd.kms.zenodot.v2.core.tokens.TokenMatch;
import dd.kms.zenodot.v2.core.tokens.TokenRule;
import dd.kms.zenodot.v2.core.tokens.TokenRules;
import dd.kms.zenodot.v2.core.tokens.TokenType;

/**
 * Token types and rules of Java that are not fixed symbols or keywords
 */
public final class JavaTokens
{
	public static final TokenType	IDENTIFIER			= new TokenType("identifier");
	public static final TokenType	NUMBER_LITERAL		= new TokenType("number literal");
	public static final TokenType	CHARACTER_LITERAL	= new TokenType("character literal");
	public static final TokenType	STRING_LITERAL		= new TokenType("string literal");
	public static final TokenType	TEXT_BLOCK			= new TokenType("text block");

	static final String				TEXT_BLOCK_DELIMITER	= "\"\"\"";

	private static final String		MISSING_LINE_BREAK	= "The text of a text block must start in a new line after '" + TEXT_BLOCK_DELIMITER + "'";

	private static final String		MISPLACED_UNDERSCORE	= "An underscore is only allowed between the digits of a number";

	private static final String		EXPONENT			= "([eE][+-]?[0-9][0-9_]*)";
	private static final String		NUMBER_REGEX		=
		"0[xX]([0-9a-fA-F_]+\\.?|[0-9a-fA-F_]*\\.[0-9a-fA-F_]+)[pP][+-]?[0-9][0-9_]*[fFdD]?"
		+ "|0[xX][0-9a-fA-F_]+[lL]?"
		+ "|0[bB][01_]+[lL]?"
		+ "|[0-9][0-9_]*\\.([0-9][0-9_]*)?" + EXPONENT + "?[fFdD]?"
		+ "|\\.[0-9][0-9_]*" + EXPONENT + "?[fFdD]?"
		+ "|[0-9][0-9_]*" + EXPONENT + "[fFdD]?"
		+ "|[0-9][0-9_]*[fFdDlL]?";

	public static TokenRule identifiers() {
		return TokenRules.identifier(IDENTIFIER);
	}

	public static TokenRule numberLiterals() {
		TokenRule rule = TokenRules.pattern(NUMBER_LITERAL, NUMBER_REGEX);
		return new TokenRule()
		{
			@Override
			public TokenType getType() {
				return NUMBER_LITERAL;
			}

			@Override
			public TokenMatch match(CharSequence text, int position) {
				TokenMatch match = rule.match(text, position);
				return match != null && hasMisplacedUnderscore(text.subSequence(position, match.getEnd()).toString())
					? TokenMatch.withError(match.getEnd(), MISPLACED_UNDERSCORE, false)
					: match;
			}
		};
	}

	/**
	 * Underscores are only allowed between digits (JLS 3.10.1, 3.10.2)
	 */
	private static boolean hasMisplacedUnderscore(String literal) {
		boolean isHexadecimal = literal.startsWith("0x") || literal.startsWith("0X");
		int radix = isHexadecimal ? 16 : 10;
		for (int i = 0; i < literal.length(); i++) {
			char c = literal.charAt(i);
			if (c == 'p' || c == 'P') {
				// the exponent of a hexadecimal number is decimal
				radix = 10;
			}
			if (c == '_' && !(isDigitOrUnderscore(literal, i - 1, radix) && isDigitOrUnderscore(literal, i + 1, radix))) {
				return true;
			}
		}
		return false;
	}

	private static boolean isDigitOrUnderscore(String literal, int position, int radix) {
		return position >= 0 && position < literal.length() && (literal.charAt(position) == '_' || Character.digit(literal.charAt(position), radix) >= 0);
	}

	public static TokenRule characterLiterals() {
		return TokenRules.quoted(CHARACTER_LITERAL, '\'', '\\');
	}

	public static TokenRule stringLiterals() {
		return TokenRules.quoted(STRING_LITERAL, '"', '\\');
	}

	/**
	 * Matches a text block (JLS 3.10.6). It is longer than the empty string literal at its start, so it wins over it.
	 */
	public static TokenRule textBlocks() {
		return new TokenRule()
		{
			@Override
			public TokenType getType() {
				return TEXT_BLOCK;
			}

			@Override
			public TokenMatch match(CharSequence text, int position) {
				if (!isDelimiterAt(text, position)) {
					return null;
				}
				int pos = position + TEXT_BLOCK_DELIMITER.length();
				while (pos < text.length() && " \t\f".indexOf(text.charAt(pos)) >= 0) {
					pos++;
				}
				boolean hasLineEnd = pos < text.length() && isLineEnd(text.charAt(pos));
				int firstLineEnd = -1;
				while (pos < text.length()) {
					if (isDelimiterAt(text, pos)) {
						int end = pos + TEXT_BLOCK_DELIMITER.length();
						return hasLineEnd ? TokenMatch.of(end) : TokenMatch.withError(end, MISSING_LINE_BREAK, false);
					}
					char c = text.charAt(pos);
					if (firstLineEnd < 0 && isLineEnd(c)) {
						firstLineEnd = pos;
					}
					pos += c == '\\' ? 2 : 1;
				}
				if (!hasLineEnd && firstLineEnd >= 0) {
					// probably no text block at all, so the next lines don't belong to it
					return TokenMatch.withError(firstLineEnd, MISSING_LINE_BREAK, false);
				}
				return TokenMatch.withError(text.length(), "Missing '" + TEXT_BLOCK_DELIMITER + "'", true);
			}
		};
	}

	private static boolean isDelimiterAt(CharSequence text, int position) {
		int end = position + TEXT_BLOCK_DELIMITER.length();
		return end <= text.length() && TEXT_BLOCK_DELIMITER.contentEquals(text.subSequence(position, end));
	}

	private static boolean isLineEnd(char c) {
		return c == '\n' || c == '\r';
	}
}
