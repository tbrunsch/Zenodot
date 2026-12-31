package dd.kms.zenodot.v2.core.eval;

/**
 * Aborts a run because its timeout has been exceeded (see {@link RunGuard}) or because the thread has been
 * interrupted. Thrown by {@link RunGuard#step(String, dd.kms.zenodot.v2.core.nodes.Node)}.<br>
 * <br>
 * It is an {@link Error} so that code between the evaluator and the host, e.g. a library that calls a function of
 * the script, does not catch it with {@code catch (Exception e)}. Scripts must not be able to catch it.
 */
public class ExecutionAbortedError extends Error
{
	private final AbortReason	reason;
	private final String		text;
	private final int			position;

	public ExecutionAbortedError(AbortReason reason, String text, int position, String message) {
		super(message);
		this.reason = reason;
		this.text = text;
		this.position = position;
	}

	public AbortReason getReason() {
		return reason;
	}

	/**
	 * The text whose execution has been aborted
	 */
	public String getText() {
		return text;
	}

	/**
	 * The start of the node that was about to be evaluated or of the text that was about to be parsed when the abort happened
	 */
	public int getPosition() {
		return position;
	}
}
