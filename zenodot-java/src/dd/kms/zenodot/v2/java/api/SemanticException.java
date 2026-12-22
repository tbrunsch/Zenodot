package dd.kms.zenodot.v2.java.api;

import dd.kms.zenodot.v2.core.common.Nullable;

/**
 * The text is well-formed, but means nothing valid, e.g. an unknown method, a type mismatch or an ambiguous call.
 * Usually nothing has been executed. Under dynamic typing, members are resolved at runtime, so this exception can
 * also be thrown after side effects.
 */
public class SemanticException extends ParseException
{
	public SemanticException(String expression, int position, String message, @Nullable Throwable cause) {
		super(expression, position, message, cause);
	}
}
