package dd.kms.zenodot.v2.java.api;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.parser.Diagnostic;

import java.util.List;

/**
 * The text is well-formed, but means nothing valid, e.g. an unknown method, a type mismatch or an ambiguous call.
 * Usually nothing has been executed. In expressions under dynamic typing, members are resolved at runtime, so this
 * exception can also be thrown after side effects. The same holds for a method of a script that ends without returning its value, because
 * this is only noticed when the method is called.
 */
public class SemanticException extends ParseException
{
	/**
	 * Creates an exception for a single error. Its entry in {@link #getErrors()} has an empty range at the position.
	 */
	public SemanticException(String text, int position, String message, @Nullable Throwable cause) {
		this(text, position, message, cause, ImmutableList.of(Diagnostic.semanticError(position, position, message)));
	}

	/**
	 * @param errors	see {@link ParseException#ParseException(String, int, String, Throwable, List)}
	 */
	public SemanticException(String text, int position, String message, @Nullable Throwable cause, List<Diagnostic> errors) {
		super(text, position, message, cause, errors);
	}
}
