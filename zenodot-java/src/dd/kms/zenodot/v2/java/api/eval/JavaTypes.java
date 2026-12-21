package dd.kms.zenodot.v2.java.api.eval;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.util.Objects;

/**
 * Factory for {@link JavaType}s
 */
public final class JavaTypes
{
	/**
	 * The type of the literal {@code null}
	 */
	public static final JavaType	NULL_TYPE	= new ClassType(null);

	public static final JavaType	OBJECT		= of(Object.class);
	public static final JavaType	VOID		= of(void.class);

	/**
	 * Returns the type for {@code clazz} or the {@link #NULL_TYPE} for {@code null}
	 */
	public static JavaType of(@Nullable Class<?> clazz) {
		return clazz == null ? NULL_TYPE : new ClassType(clazz);
	}

	private static final class ClassType implements JavaType
	{
		@Nullable
		private final Class<?>	clazz;

		ClassType(@Nullable Class<?> clazz) {
			this.clazz = clazz;
		}

		@Override
		public Class<?> toClass() {
			return clazz;
		}

		@Override
		public String getName() {
			if (clazz == null) {
				return "null";
			}
			return clazz.isArray() ? of(clazz.getComponentType()).getName() + "[]" : clazz.getName().replace('$', '.');
		}

		@Override
		public boolean equals(Object o) {
			return o instanceof ClassType && Objects.equals(clazz, ((ClassType) o).clazz);
		}

		@Override
		public int hashCode() {
			return Objects.hashCode(clazz);
		}

		@Override
		public String toString() {
			return getName();
		}
	}
}
