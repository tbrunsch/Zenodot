package dd.kms.zenodot.v2.java.api;

/**
 * Thrown by a lambda or method reference of a script that is called after the run that created it, if it fails for a reason
 * that would end a run, e.g. because an access listener blocks an access. The functional method cannot throw the checked
 * {@link ParseException}, so it is the cause.<br>
 * <br>
 * An exception that the script or the code it calls has thrown is not wrapped. An abort is thrown as
 * {@link dd.kms.zenodot.v2.core.eval.ExecutionAbortedError}.
 */
public class LambdaExecutionException extends RuntimeException
{
	private final ParseException	parseException;

	public LambdaExecutionException(ParseException parseException) {
		super(parseException.getMessage(), parseException);
		this.parseException = parseException;
	}

	public ParseException getParseException() {
		return parseException;
	}
}
