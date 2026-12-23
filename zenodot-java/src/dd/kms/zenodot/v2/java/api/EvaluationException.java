package dd.kms.zenodot.v2.java.api;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.parser.Diagnostic;

import java.util.List;

/**
 * The execution failed, e.g. because the script or code it called threw an exception (the cause), or because an
 * access listener blocked an access (its exception is the cause). Side effects may have happened.
 */
public class EvaluationException extends ParseException
{
	/**
	 * Creates an exception for a single error. Its entry in {@link #getErrors()} has an empty range at the position.
	 */
	public EvaluationException(String text, int position, String message, @Nullable Throwable cause) {
		this(text, position, message, cause, ImmutableList.of(Diagnostic.evaluationError(position, position, message, cause)));
	}

	/**
	 * @param errors	see {@link ParseException#ParseException(String, int, String, Throwable, List)}
	 */
	public EvaluationException(String text, int position, String message, @Nullable Throwable cause, List<Diagnostic> errors) {
		super(text, position, message, cause, errors);
	}
}
