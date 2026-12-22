package dd.kms.zenodot.v2.java.api;

import dd.kms.zenodot.v2.core.common.Nullable;

/**
 * The text does not follow the grammar, e.g. {@code a.b(}. Nothing has been executed.
 */
public class SyntaxException extends ParseException
{
	public SyntaxException(String expression, int position, String message, @Nullable Throwable cause) {
		super(expression, position, message, cause);
	}
}
