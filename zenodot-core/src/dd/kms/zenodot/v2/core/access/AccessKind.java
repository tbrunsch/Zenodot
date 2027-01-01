package dd.kms.zenodot.v2.core.access;

/**
 * What a script does with a construct
 */
public enum AccessKind
{
	/**
	 * The value is read, e.g. that of a field
	 */
	READ,

	/**
	 * A value is assigned, e.g. to a field. {@code x.count++} is a {@link #READ} and a {@link #WRITE}.
	 */
	WRITE,

	/**
	 * The construct is executed, e.g. a method, a constructor, or a node kind of an extension. For a class, an object of it is created.
	 */
	CALL,

	/**
	 * The construct is only named, e.g. a class in a declaration or in {@code Math.max(1, 2)}. This is no access at
	 * runtime, so listeners are not called.
	 */
	REFERENCE
}
