package dd.kms.zenodot.v2.core.parser;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.util.Objects;

/**
 * An error in a text: a syntax error (found by the parser), a semantic error (found when resolving the tree) or an
 * evaluation error (an evaluation failed, e.g. because called code threw an exception or an access was denied)
 */
public final class Diagnostic
{
	public enum Kind { SYNTAX, SEMANTIC, EVALUATION }

	public static Diagnostic syntaxError(int start, int end, String message, boolean incomplete) {
		return new Diagnostic(Kind.SYNTAX, start, end, message, incomplete, null);
	}

	public static Diagnostic semanticError(int start, int end, String message) {
		return new Diagnostic(Kind.SEMANTIC, start, end, message, false, null);
	}

	/**
	 * @param cause	the exception that made the evaluation fail
	 */
	public static Diagnostic evaluationError(int start, int end, String message, @Nullable Throwable cause) {
		return new Diagnostic(Kind.EVALUATION, start, end, message, false, cause);
	}

	private final Kind			kind;
	private final int			start;
	private final int			end;
	private final String		message;
	private final boolean		incomplete;
	@Nullable
	private final Throwable		cause;

	private Diagnostic(Kind kind, int start, int end, String message, boolean incomplete, @Nullable Throwable cause) {
		this.kind = kind;
		this.start = start;
		this.end = end;
		this.message = message;
		this.incomplete = incomplete;
		this.cause = cause;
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

	/**
	 * Returns the exception that made an evaluation fail, or {@code null} for syntax and semantic errors
	 */
	@Nullable
	public Throwable getCause() {
		return cause;
	}

	/**
	 * The cause is not compared: two errors of the same kind with the same range and message are the same error.
	 */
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
