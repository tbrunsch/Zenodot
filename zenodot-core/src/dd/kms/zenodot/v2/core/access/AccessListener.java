package dd.kms.zenodot.v2.core.access;

/**
 * Called at runtime before a script accesses a construct, tagged or not. Throwing an exception blocks the access;
 * the evaluation then fails with an exception whose cause is this exception. A listener that only cares about
 * certain tags checks {@link Access#getTags(boolean)} and returns for all other accesses. A listener that throws for
 * every construct not on a list of allowed constructs implements default-deny.<br>
 * <br>
 * Limits: the listener only sees the accesses the language reports. Code inside called methods is not covered.
 * Listeners are a protection layer, but no complete sandbox: an allowed construct may itself do anything.
 */
@FunctionalInterface
public interface AccessListener
{
	void beforeAccess(Access access) throws Exception;
}
