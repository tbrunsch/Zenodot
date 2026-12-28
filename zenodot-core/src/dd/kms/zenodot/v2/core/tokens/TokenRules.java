package dd.kms.zenodot.v2.core.tokens;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.util.function.IntPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Factory for common token rules
 */
public final class TokenRules
{
	/**
	 * Token type of whitespace and comments. The tokenizer skips tokens of rules registered as trivia.
	 */
	public static final TokenType	TRIVIA	= new TokenType("whitespace or comment");

	/**
	 * Matches exactly {@code text}. If {@code text} ends with a character that may be part of an identifier
	 * (e.g. the keyword {@code if}), then the rule does not match if such a character follows. Hence,
	 * {@code if} does not match the beginning of {@code iffy}.
	 */
	public static TokenRule fixedText(TokenType type, String text) {
		return fixedText(type, text, null);
	}

	/**
	 * Like {@link #fixedText(TokenType, String)}, but with a lookahead condition: The rule does not match if
	 * the character after {@code text} satisfies {@code forbiddenNextCharacter}. Example: C#'s {@code ?.} must
	 * not match in {@code b?.5:1}, which means {@code b ? .5 : 1} in Java.
	 */
	public static TokenRule fixedText(TokenType type, String text, @Nullable IntPredicate forbiddenNextCharacter) {
		if (text.isEmpty()) {
			throw new IllegalArgumentException("The text of a token must not be empty");
		}
		boolean isWordLike = Character.isJavaIdentifierPart(text.charAt(text.length() - 1));
		return new TokenRule()
		{
			@Override
			public TokenType getType() {
				return type;
			}

			@Override
			public TokenMatch match(CharSequence input, int position) {
				int end = position + text.length();
				if (end > input.length()) {
					return null;
				}
				for (int i = 0; i < text.length(); i++) {
					if (input.charAt(position + i) != text.charAt(i)) {
						return null;
					}
				}
				if (end < input.length()) {
					char nextCharacter = input.charAt(end);
					if (isWordLike && Character.isJavaIdentifierPart(nextCharacter)) {
						return null;
					}
					if (forbiddenNextCharacter != null && forbiddenNextCharacter.test(nextCharacter)) {
						return null;
					}
				}
				return TokenMatch.of(end);
			}

			@Override
			public boolean isFixedText() {
				return true;
			}

			@Override
			public String toString() {
				return "'" + text + "'";
			}
		};
	}

	/**
	 * Matches the regular expression at the current position. Empty matches are ignored.
	 */
	public static TokenRule pattern(TokenType type, String regex) {
		Pattern pattern = Pattern.compile(regex);
		return new TokenRule()
		{
			@Override
			public TokenType getType() {
				return type;
			}

			@Override
			public TokenMatch match(CharSequence text, int position) {
				Matcher matcher = pattern.matcher(text);
				matcher.region(position, text.length());
				if (!matcher.lookingAt() || matcher.end() == position) {
					return null;
				}
				return TokenMatch.of(matcher.end());
			}
		};
	}

	/**
	 * Matches Java identifiers
	 */
	public static TokenRule identifier(TokenType type) {
		return new TokenRule()
		{
			@Override
			public TokenType getType() {
				return type;
			}

			@Override
			public TokenMatch match(CharSequence text, int position) {
				if (!Character.isJavaIdentifierStart(text.charAt(position))) {
					return null;
				}
				int end = position + 1;
				while (end < text.length() && Character.isJavaIdentifierPart(text.charAt(end))) {
					end++;
				}
				return TokenMatch.of(end);
			}
		};
	}

	/**
	 * Matches text enclosed in {@code quote}. The character {@code escape} escapes the next character. A
	 * literal that is not terminated before the end of the line is accepted with an error, so code completion
	 * can work inside it.
	 */
	public static TokenRule quoted(TokenType type, char quote, char escape) {
		return new TokenRule()
		{
			@Override
			public TokenType getType() {
				return type;
			}

			@Override
			public TokenMatch match(CharSequence text, int position) {
				if (text.charAt(position) != quote) {
					return null;
				}
				int pos = position + 1;
				while (pos < text.length()) {
					char c = text.charAt(pos);
					if (c == quote) {
						return TokenMatch.of(pos + 1);
					}
					if (isLineEnd(c)) {
						break;
					}
					pos++;
					if (c == escape && pos < text.length() && !isLineEnd(text.charAt(pos))) {
						pos++;
					}
				}
				return TokenMatch.withError(pos, "Missing '" + quote + "'", pos == text.length());
			}
		};
	}

	/**
	 * Trivia rule for whitespace
	 */
	public static TokenRule whitespace() {
		return new TokenRule()
		{
			@Override
			public TokenType getType() {
				return TRIVIA;
			}

			@Override
			public TokenMatch match(CharSequence text, int position) {
				int end = position;
				while (end < text.length() && Character.isWhitespace(text.charAt(end))) {
					end++;
				}
				return end > position ? TokenMatch.of(end) : null;
			}
		};
	}

	/**
	 * Trivia rule for comments from {@code prefix} until the end of the line
	 */
	public static TokenRule lineComment(String prefix) {
		return new TokenRule()
		{
			@Override
			public TokenType getType() {
				return TRIVIA;
			}

			@Override
			public TokenMatch match(CharSequence text, int position) {
				if (!startsWith(text, position, prefix)) {
					return null;
				}
				int end = position + prefix.length();
				while (end < text.length() && !isLineEnd(text.charAt(end))) {
					end++;
				}
				return TokenMatch.of(end);
			}
		};
	}

	/**
	 * Trivia rule for comments enclosed in {@code open} and {@code close}
	 */
	public static TokenRule blockComment(String open, String close) {
		return new TokenRule()
		{
			@Override
			public TokenType getType() {
				return TRIVIA;
			}

			@Override
			public TokenMatch match(CharSequence text, int position) {
				if (!startsWith(text, position, open)) {
					return null;
				}
				for (int pos = position + open.length(); pos < text.length(); pos++) {
					if (startsWith(text, pos, close)) {
						return TokenMatch.of(pos + close.length());
					}
				}
				return TokenMatch.withError(text.length(), "Missing '" + close + "'", true);
			}
		};
	}

	private static boolean isLineEnd(char c) {
		return c == '\n' || c == '\r';
	}

	static boolean startsWith(CharSequence text, int position, String prefix) {
		if (position + prefix.length() > text.length()) {
			return false;
		}
		for (int i = 0; i < prefix.length(); i++) {
			if (text.charAt(position + i) != prefix.charAt(i)) {
				return false;
			}
		}
		return true;
	}
}
