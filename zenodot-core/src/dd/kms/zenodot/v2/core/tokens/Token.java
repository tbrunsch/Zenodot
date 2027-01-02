package dd.kms.zenodot.v2.core.tokens;

import dd.kms.zenodot.v2.core.common.Nullable;

/**
 * A token of the text. The range {@code [start, end)} does not contain leading whitespace or comments.
 */
public final class Token
{
	private final TokenType	type;
	private final String	text;
	private final int		start;
	private final int		end;
	@Nullable
	private final String	error;
	private final boolean	incomplete;

	public Token(TokenType type, String text, int start, int end, @Nullable String error, boolean incomplete) {
		this.type = type;
		this.text = text;
		this.start = start;
		this.end = end;
		this.error = error;
		this.incomplete = incomplete;
	}

	public TokenType getType() {
		return type;
	}

	/**
	 * Returns the text without characters that have no meaning, e.g. invisible ones in the name of a variable. So it can be
	 * shorter than the range of the token, see {@link TokenRule#getTokenText(String)}.
	 */
	public String getText() {
		return text;
	}

	public int getStart() {
		return start;
	}

	public int getEnd() {
		return end;
	}

	/**
	 * See {@link TokenMatch#getError()}
	 */
	@Nullable
	public String getError() {
		return error;
	}

	/**
	 * See {@link TokenMatch#isIncomplete()}
	 */
	public boolean isIncomplete() {
		return incomplete;
	}

	public boolean is(TokenType type) {
		return this.type == type;
	}

	@Override
	public String toString() {
		return type == TokenType.END_OF_TEXT ? type.getName() : "'" + text + "'";
	}
}
