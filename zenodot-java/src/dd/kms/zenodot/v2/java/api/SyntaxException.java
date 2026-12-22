package dd.kms.zenodot.v2.java.api;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.parser.Diagnostic;

import java.util.List;

/**
 * The text does not follow the grammar, e.g. {@code a.b(}. Nothing has been executed.
 */
public class SyntaxException extends ParseException
{
	/**
	 * Creates an exception for a single error. Its entry in {@link #getErrors()} has an empty range at the position.
	 */
	public SyntaxException(String text, int position, String message, @Nullable Throwable cause) {
		this(text, position, message, cause, ImmutableList.of(Diagnostic.syntaxError(position, position, message, false)));
	}

	/**
	 * @param errors	see {@link ParseException#ParseException(String, int, String, Throwable, List)}
	 */
	public SyntaxException(String text, int position, String message, @Nullable Throwable cause, List<Diagnostic> errors) {
		super(text, position, message, cause, errors);
	}
}
