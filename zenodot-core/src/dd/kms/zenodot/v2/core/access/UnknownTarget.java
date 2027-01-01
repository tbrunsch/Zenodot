package dd.kms.zenodot.v2.core.access;

/**
 * The construct of an access whose target could not be determined, because a value is not known yet or because an {@link AccessTargetProvider}
 * has failed. It always has the tag {@link #TAG}. Zenodot does not deny such an access, the listeners decide.
 */
public final class UnknownTarget
{
	public static final String	TAG	= "unknown target";

	private final String	reason;

	UnknownTarget(String reason) {
		this.reason = reason;
	}

	/**
	 * Why the target is not known
	 */
	public String getReason() {
		return reason;
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof UnknownTarget && reason.equals(((UnknownTarget) o).reason);
	}

	@Override
	public int hashCode() {
		return reason.hashCode();
	}

	@Override
	public String toString() {
		return "unknown target (" + reason + ")";
	}
}
