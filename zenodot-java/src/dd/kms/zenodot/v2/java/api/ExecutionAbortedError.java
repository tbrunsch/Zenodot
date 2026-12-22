package dd.kms.zenodot.v2.java.api;

/**
 * Aborts a run of the interpreter because a limit has been reached (see
 * {@link dd.kms.zenodot.v2.java.api.settings.ExecutionLimits}) or because the thread has been interrupted.<br>
 * <br>
 * Methods of the parsers report it as {@link ExecutionAbortedException}. A lambda created by a script or by a
 * {@link LambdaExpressionParser} throws it unchanged when it is called after the run that created it, because
 * the functional method cannot throw a checked exception.<br>
 * <br>
 * It is an {@link Error} so that code between the interpreter and the host, e.g. a library that calls a lambda of
 * the script, does not catch it with {@code catch (Exception e)}. Scripts cannot catch it.
 */
public class ExecutionAbortedError extends Error
{
	private final AbortReason	reason;
	private final String		expression;
	private final int			position;

	public ExecutionAbortedError(AbortReason reason, String expression, int position, String message) {
		super(message);
		this.reason = reason;
		this.expression = expression;
		this.position = position;
	}

	public AbortReason getReason() {
		return reason;
	}

	/**
	 * The text whose execution has been aborted
	 */
	public String getExpression() {
		return expression;
	}

	/**
	 * The start of the node that was about to be evaluated when the abort happened
	 */
	public int getPosition() {
		return position;
	}
}
