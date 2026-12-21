package dd.kms.zenodot.v2.java.api;

import java.text.MessageFormat;

/**
 * Thrown if a text cannot be parsed, resolved or evaluated. The position is the start of the reported error:
 * Of all errors, the one that starts furthest left is reported. If an exception is thrown by code called
 * from the script, then it is the cause of this exception.
 */
public class ParseException extends Exception
{
	private final String	expression;
	private final int		position;

	public ParseException(String expression, int position, String message, Throwable cause) {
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
