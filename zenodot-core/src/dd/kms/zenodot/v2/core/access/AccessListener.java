package dd.kms.zenodot.v2.core.access;

/**
 * Called at runtime before a script accesses a construct, tagged or not. Throwing an exception blocks the access and
 * ends the run: neither the script nor the code it calls can catch the exception. The evaluation then fails with an
 * exception whose cause is this exception. A listener that only cares about
 * certain tags checks {@link Access#getTags(boolean)} and returns for all other accesses. A listener that throws for
 * every construct without a certain tag, e.g. "allowed", implements default-deny. Use a tag for this rather than comparing
 * constructs: the accessed method may override the one the host has allowed (e.g. {@code ArrayList.size()} instead of
 * {@code List.size()}), and tags are inherited by overriding methods.<br>
 * <br>
 * Limits: the listener only sees the accesses the language reports. In Java, these are neither array elements nor the
 * {@code length} of an array. Code inside called methods is not covered.
 * Listeners are a protection layer, but no complete sandbox: an allowed construct may itself do anything.
 */
@FunctionalInterface
public interface AccessListener
{
	void beforeAccess(Access access) throws Exception;
}
