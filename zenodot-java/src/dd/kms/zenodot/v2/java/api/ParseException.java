package dd.kms.zenodot.v2.java.api;

import java.text.MessageFormat;

/**
 * Thrown if a text cannot be parsed, resolved or evaluated. The subclass tells the kind of the reported error:
 * <ul>
 *     <li>{@link SyntaxException}: the text does not follow the grammar,</li>
 *     <li>{@link SemanticException}: the text is well-formed, but means nothing valid (e.g. an unknown method),</li>
 *     <li>{@link EvaluationException}: the execution failed; side effects may have happened.</li>
 * </ul>
 * The position is the start of the reported error: of all errors, the one that starts furthest left is reported.
 */
public abstract class ParseException extends Exception
{
	private final String	expression;
	private final int		position;

	protected ParseException(String expression, int position, String message, Throwable cause) {
		super(MessageFormat.format("Parse exception at position {0}: {1}", position, message), cause);
		this.expression = expression;
		this.position = position;
	}

	public String getExpression() {
		return expression;
	}

	public int getPosition() {
		return position;
	}
}
