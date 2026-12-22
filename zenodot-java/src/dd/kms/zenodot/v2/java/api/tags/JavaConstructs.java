package dd.kms.zenodot.v2.java.api.tags;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.lang.reflect.Member;

/**
 * Helpers for the constructs of Java scripts as they appear in {@link dd.kms.zenodot.v2.core.access.ConstructUse}
 * and {@link dd.kms.zenodot.v2.core.access.Access}: a {@link PackageRef}, a {@link Class}, a
 * {@link java.lang.reflect.Field}, a {@link java.lang.reflect.Method}, a {@link java.lang.reflect.Constructor}, or
 * the node class of an extension.
 */
public final class JavaConstructs
{
	/**
	 * For fields, methods and constructors the class that declares them, else {@code null}. Its tags can be read
	 * with {@link dd.kms.zenodot.v2.core.access.Tags#getTags(Object, boolean)}.
	 */
	@Nullable
	public static Class<?> getDeclaringClass(Object construct) {
		return construct instanceof Member ? ((Member) construct).getDeclaringClass() : null;
	}
}
