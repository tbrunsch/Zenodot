package dd.kms.zenodot.v2.core.access;

import dd.kms.zenodot.v2.core.common.Nullable;

/**
 * The access an {@link AccessTargetProvider} gets. While a script is running, all values are known. If a text is only checked, a language
 * knows at most the values that are written in it. If a provider asks for another one, it ends and the target is an {@link UnknownTarget}.
 */
public final class AccessCall
{
	/**
	 * Stands for a value that is not known in a check. Listeners never get it.
	 */
	public static final Object	UNKNOWN_VALUE	= new Object()
	{
		@Override
		public String toString() {
			return "unknown value";
		}
	};

	private final Access	access;

	AccessCall(Access access) {
		this.access = access;
	}

	/**
	 * What is accessed. It is not always the construct the provider is registered for, e.g. if a method overrides it.
	 */
	public Object getConstruct() {
		return access.getConstruct();
	}

	public AccessKind getKind() {
		return access.getKind();
	}

	/**
	 * The object that is accessed, or {@code null} if there is none
	 */
	@Nullable
	public Object getInstance() {
		return checkIsKnown(access.getInstance(), "The object");
	}

	/**
	 * An argument of the call, or the value that is written. Variable arguments are one array, as in the called Java method.
	 *
	 * @param index	starts at 0
	 */
	@Nullable
	public Object getArgument(int index) {
		return checkIsKnown(getArgumentOrUnknown(index), "Argument " + (index + 1));
	}

	private void checkIndex(int index) {
		if (index >= getNumArguments()) {
			throw new IllegalArgumentException("There is no argument " + (index + 1));
		}
	}

	public int getNumArguments() {
		return access.getArguments().size();
	}

	/**
	 * Like {@link #getInstance()}, but returns {@link #UNKNOWN_VALUE} if the object is not known. Use it to pass the object on to an
	 * {@link AccessTarget} without looking at it. So the target is known even if its object is not.
	 */
	@Nullable
	public Object getInstanceOrUnknown() {
		return access.getInstance();
	}

	/**
	 * Like {@link #getArgument(int)}, but returns {@link #UNKNOWN_VALUE} if the argument is not known, see {@link #getInstanceOrUnknown()}
	 */
	@Nullable
	public Object getArgumentOrUnknown(int index) {
		checkIndex(index);
		return access.getArguments().get(index);
	}

	@Nullable
	private static Object checkIsKnown(@Nullable Object value, String description) {
		if (value == UNKNOWN_VALUE) {
			throw new UnknownValueException(description + " is only known at runtime");
		}
		return value;
	}

	static final class UnknownValueException extends RuntimeException
	{
		UnknownValueException(String message) {
			super(message, null, false, false);
		}
	}
}
