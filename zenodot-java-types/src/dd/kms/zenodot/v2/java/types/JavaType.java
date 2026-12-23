package dd.kms.zenodot.v2.java.types;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.util.Collections;
import java.util.List;

/**
 * Zenodot's own representation of a Java type, including its type arguments. Use {@link JavaTypes} to create
 * instances and {@link GenericTypes} to determine the types of members.<br>
 * <br>
 * A type argument can be a wildcard. Such a {@code JavaType} only occurs as type argument, never as the type of a
 * value.
 */
public interface JavaType
{
	/**
	 * Returns the class that represents this type at runtime (its erasure), or {@code null} for the null type
	 */
	@Nullable
	Class<?> toClass();

	/**
	 * Returns the type arguments. The list is empty if the class is not generic or if the type is raw.
	 */
	default List<JavaType> getTypeArguments() {
		return Collections.emptyList();
	}

	/**
	 * Returns the type of the elements of an array, or {@code null} if this is no array type
	 */
	@Nullable
	default JavaType getComponentType() {
		Class<?> clazz = toClass();
		return clazz != null && clazz.isArray() ? JavaTypes.of(clazz.getComponentType()) : null;
	}

	/**
	 * Returns the name as it is written in Java code with qualified class names, e.g.
	 * {@code java.util.List<java.lang.String>}, {@code java.util.Map.Entry} or {@code int[]}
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
