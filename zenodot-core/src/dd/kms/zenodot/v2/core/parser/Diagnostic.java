package dd.kms.zenodot.v2.core.parser;

import java.util.Objects;

/**
 * A syntax error (found by the parser) or a semantic error (found when resolving or evaluating the tree)
 */
public final class Diagnostic
{
	public enum Kind { SYNTAX, SEMANTIC }

	public static Diagnostic syntaxError(int start, int end, String message, boolean incomplete) {
		return new Diagnostic(Kind.SYNTAX, start, end, message, incomplete);
	}

	public static Diagnostic semanticError(int start, int end, String message) {
		return new Diagnostic(Kind.SEMANTIC, start, end, message, false);
	}

	private final Kind		kind;
	private final int		start;
	private final int		end;
	private final String	message;
	private final boolean	incomplete;

	private Diagnostic(Kind kind, int start, int end, String message, boolean incomplete) {
		this.kind = kind;
		this.start = start;
		this.end = end;
		this.message = message;
		this.incomplete = incomplete;
	}

	public Kind getKind() {
		return kind;
	}

	public int getStart() {
		return start;
	}

	public int getEnd() {
		return end;
	}

	public String getMessage() {
		return message;
	}

	/**
	 * Returns true if the error is caused by the end of the text, e.g. an unterminated string literal.
	 * Code completion ignores such errors because the user is still typing.
	 */
	public boolean isIncomplete() {
		return incomplete;
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) return true;
		if (o == null || getClass() != o.getClass()) return false;
		Diagnostic that = (Diagnostic) o;
		return start == that.start
			&& end == that.end
			&& incomplete == that.incomplete
			&& kind == that.kind
			&& message.equals(that.message);
	}

	@Override
	public int hashCode() {
		return Objects.hash(kind, start, end, message, incomplete);
	}

	@Override
	public String toString() {
		return kind + " error at " + start + ": " + message;
	}
}
