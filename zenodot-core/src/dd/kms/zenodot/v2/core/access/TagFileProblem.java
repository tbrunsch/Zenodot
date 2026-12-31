package dd.kms.zenodot.v2.core.access;

/**
 * An error or a warning about a line of a {@link TagFile}
 */
public final class TagFileProblem
{
	private final int		line;
	private final String	message;

	/**
	 * @param line	the number of the line, starting with 1
	 */
	public TagFileProblem(int line, String message) {
		this.line = line;
		this.message = message;
	}

	public int getLine() {
		return line;
	}

	public String getMessage() {
		return message;
	}

	@Override
	public String toString() {
		return "Line " + line + ": " + message;
	}
}
