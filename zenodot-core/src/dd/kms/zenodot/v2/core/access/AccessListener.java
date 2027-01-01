package dd.kms.zenodot.v2.core.access;

/**
 * Called at runtime before a script accesses a construct, tagged or not. Throwing an exception blocks the access and
 * ends the run: neither the script nor the code it calls can catch the exception. The evaluation then fails with an
 * exception whose cause is this exception. A listener that only cares about
 * certain tags checks {@link Access#getTags(boolean)} and returns for all other accesses. Use tags rather than comparing
 * constructs: the accessed method may override the one the host has in mind (e.g. {@code ArrayList.clear()} instead of
 * {@code List.clear()}), and tags are inherited by overriding methods.<br>
 * <br>
 * A listener can wait, e.g. for an answer of the user: a timeout of the run stands still meanwhile. So a listener that never returns blocks the
 * run forever.<br>
 * <br>
 * Limits: the listener only sees the accesses the language reports. In Java, these are neither array elements nor the
 * {@code length} of an array. Code inside called methods is not covered.
 * Listeners are one layer of protection, but no sandbox: a construct without a tag may do anything.
 */
@FunctionalInterface
public interface AccessListener
{
	void beforeAccess(Access access) throws Exception;
}
