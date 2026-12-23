package dd.kms.zenodot.v2.core.parser;

/**
 * Line and column of a position in a text, both starting at 1. Lines end with {@code \n}, {@code \r\n} or {@code \r}. A tab
 * counts as one column.
 */
public final class TextPosition
{
	/**
	 * @param position	a position between 0 and the length of the text, e.g. {@link Diagnostic#getStart()}
	 */
	public static TextPosition of(String text, int position) {
		if (position < 0 || position > text.length()) {
			throw new IllegalArgumentException("Invalid position " + position + " for a text of length " + text.length());
		}
		int line = 1;
		int lineStart = 0;
		for (int i = 0; i < position; i++) {
			char c = text.charAt(i);
			boolean isLineEnd = c == '\n' || c == '\r' && !(i + 1 < text.length() && text.charAt(i + 1) == '\n');
			if (isLineEnd) {
				line++;
				lineStart = i + 1;
			}
		}
		return new TextPosition(line, position - lineStart + 1);
	}

	private final int	line;
	private final int	column;

	private TextPosition(int line, int column) {
		this.line = line;
		this.column = column;
	}

	public int getLine() {
		return line;
	}

	public int getColumn() {
		return column;
	}

	@Override
	public String toString() {
		return "line " + line + ", column " + column;
	}
}
