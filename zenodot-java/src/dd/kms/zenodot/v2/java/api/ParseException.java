package dd.kms.zenodot.v2.java.api;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodot.v2.core.parser.Diagnostic;
import dd.kms.zenodot.v2.core.parser.TextPosition;

import java.util.List;

/**
 * Thrown if a text cannot be parsed, resolved or evaluated. The subclass tells the kind of the reported error:
 * <ul>
 *     <li>{@link SyntaxException}: the text does not follow the grammar,</li>
 *     <li>{@link SemanticException}: the text is well-formed, but means nothing valid (e.g. an unknown method),</li>
 *     <li>{@link EvaluationException}: the execution failed; side effects may have happened.</li>
 * </ul>
 * The position is the start of the reported error: of all errors, the one that starts furthest left is reported.
 * {@link #getErrors()} lists all errors.
 */
public abstract class ParseException extends Exception
{
	private final String					text;
	private final int						position;
	private final ImmutableList<Diagnostic>	errors;

	/**
	 * @param errors	all errors, sorted in the order of
	 * 					{@link dd.kms.zenodot.v2.core.parser.Diagnostics#REPORTING_ORDER}; the first one is the reported
	 * 					error described by the other parameters
	 */
	protected ParseException(String text, int position, String message, Throwable cause, List<Diagnostic> errors) {
		super("Parse exception at position " + position + describeLine(text, position) + ": " + message, cause);
		this.text = text;
		this.position = position;
		this.errors = ImmutableList.copyOf(errors);
	}

	/**
	 * In a text with several lines, nobody wants to count characters
	 */
	private static String describeLine(String text, int position) {
		boolean isValid = position >= 0 && position <= text.length();
		return isValid && text.trim().contains("\n") ? " (" + TextPosition.of(text, position) + ")" : "";
	}

	public String getText() {
		return text;
	}

	public int getPosition() {
		return position;
	}

	/**
	 * Returns the line and the column of {@link #getPosition()}. For the other errors use
	 * {@code TextPosition.of(getText(), error.getStart())}.
	 */
	public TextPosition getTextPosition() {
		return TextPosition.of(text, position);
	}

	/**
	 * Returns all errors of the run that threw this exception, sorted by their start. The first one is the reported
	 * error. Only an analysis finds several errors: it records the first error of each statement and continues with
	 * the next statement. An execution stops at its first error, so this list has one entry if the execution fails
	 * after a successful analysis, or if no analysis runs (for an expression without syntax errors under
	 * {@link dd.kms.zenodot.v2.java.api.settings.EvaluationMode#DYNAMIC_TYPING DYNAMIC_TYPING}).
	 * Code completion only lists the errors before the caret.
	 */
	public List<Diagnostic> getErrors() {
		return errors;
	}
}
