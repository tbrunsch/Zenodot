package dd.kms.zenodot.v2.core.tokens;

import dd.kms.zenodot.v2.core.common.Nullable;

/**
 * Recognizes one kind of token at a given position. Create token rules with {@link TokenRules} or
 * implement this interface for special tokens.<br>
 * <br>
 * If several token rules match at the same position, then the longest match wins. If matches are equally
 * long, then rules with fixed text (keywords, operators) win over other rules, and otherwise the rule
 * registered last wins. So an extension can add a rule for a special case of an existing token.
 */
public interface TokenRule
{
	TokenType getType();

	/**
	 * Returns {@code null} if the rule does not match at {@code position}. Otherwise, the match must be
	 * non-empty, i.e., its end must be greater than {@code position}.
	 */
	@Nullable
	TokenMatch match(CharSequence text, int position);

	/**
	 * Returns the text of the token for the characters matched by {@link #match}. Both are usually equal, but a language can
	 * have several spellings of the same token.
	 */
	default String getTokenText(String matchedText) {
		return matchedText;
	}

	/**
	 * Rules with fixed text win over other rules if both match text of the same length. This is how
	 * keywords win over identifiers.
	 */
	default boolean isFixedText() {
		return false;
	}
}
