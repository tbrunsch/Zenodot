package dd.kms.zenodot.v2.java.api;

import dd.kms.zenodot.v2.core.common.Nullable;

/**
 * The execution failed, e.g. because the script or code it called threw an exception (the cause), or because a tag
 * listener blocked an access (its exception is the cause). Side effects may have happened.
 */
public class EvaluationException extends ParseException
{
	public EvaluationException(String expression, int position, String message, @Nullable Throwable cause) {
		super(expression, position, message, cause);
	}
}
