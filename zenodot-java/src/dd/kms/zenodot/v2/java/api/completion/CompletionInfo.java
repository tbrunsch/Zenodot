package dd.kms.zenodot.v2.java.api.completion;

/**
 * Positions of the token the caret is on. For string literals, the token text is the content between the
 * quotes.
 */
public final class CompletionInfo
{
	private final String	text;
	private final int		caretPosition;
	private final int		tokenStartPosition;
	private final int		tokenEndPosition;
	private final int		tokenTextStartPosition;
	private final int		tokenTextEndPosition;

	public CompletionInfo(String text, int caretPosition, int tokenStartPosition, int tokenEndPosition, int tokenTextStartPosition, int tokenTextEndPosition) {
		this.text = text;
		this.caretPosition = caretPosition;
		this.tokenStartPosition = tokenStartPosition;
		this.tokenEndPosition = tokenEndPosition;
		this.tokenTextStartPosition = tokenTextStartPosition;
		this.tokenTextEndPosition = tokenTextEndPosition;
	}

	public int getTokenStartPosition() {
		return tokenStartPosition;
	}

	public int getTokenEndPosition() {
		return tokenEndPosition;
	}

	public int getTokenTextStartPosition() {
		return tokenTextStartPosition;
	}

	public int getTokenTextEndPosition() {
		return tokenTextEndPosition;
	}

	public int getCaretPosition() {
		return caretPosition;
	}

	public String getTokenText() {
		return text.substring(tokenTextStartPosition, tokenTextEndPosition);
	}

	public String getTokenTextUntilCaret() {
		return text.substring(tokenTextStartPosition, Math.max(tokenTextStartPosition, Math.min(tokenTextEndPosition, caretPosition)));
	}
}
