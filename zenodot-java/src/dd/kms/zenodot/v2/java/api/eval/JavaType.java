package dd.kms.zenodot.v2.java.api.eval;

import dd.kms.zenodot.v2.core.common.Nullable;

/**
 * Zenodot's own type representation. The first implementation wraps {@link Class}; later implementations
 * can represent types declared in a script or generic types. Use {@link JavaTypes} to create instances.
 */
public interface JavaType
{
	/**
	 * Returns the class that represents this type at runtime, or {@code null} for the null type
	 */
	@Nullable
	Class<?> toClass();

	/**
	 * Returns the name as it is written in Java code, e.g. {@code java.util.Map.Entry} or {@code int[]}
	 */
	String getName();

	default boolean isNullType() {
		return toClass() == null;
	}

	default boolean isPrimitive() {
		Class<?> clazz = toClass();
		return clazz != null && clazz.isPrimitive();
	}
}
