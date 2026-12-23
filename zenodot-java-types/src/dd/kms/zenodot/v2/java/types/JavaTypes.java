package dd.kms.zenodot.v2.java.types;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.lang.reflect.Array;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Factory for {@link JavaType}s
 */
public final class JavaTypes
{
	/**
	 * Every operation of a script needs the type of its result
	 */
	private static final ClassValue<JavaType>	CLASS_TYPES						= new ClassValue<JavaType>()
	{
		@Override
		protected JavaType computeValue(Class<?> clazz) {
			return new ClassType(clazz, Collections.emptyList(), null, Collections.emptyMap());
		}
	};
	private static final ClassValue<JavaType>	TYPES_WITH_UNKNOWN_ARGUMENTS	= new ClassValue<JavaType>()
	{
		@Override
		protected JavaType computeValue(Class<?> clazz) {
			int numParameters = clazz.getTypeParameters().length;
			return numParameters == 0 ? of(clazz) : new ClassType(clazz, Collections.nCopies(numParameters, WILDCARD), null, Collections.emptyMap());
		}
	};

	/**
	 * The type of the literal {@code null}
	 */
	public static final JavaType	NULL_TYPE	= new ClassType(null, Collections.emptyList(), null, Collections.emptyMap());

	public static final JavaType	OBJECT		= of(Object.class);
	public static final JavaType	VOID		= of(void.class);

	/**
	 * The type argument {@code ?}
	 */
	public static final JavaType	WILDCARD	= new Wildcard(null, null);

	/**
	 * Returns the type for {@code clazz} or the {@link #NULL_TYPE} for {@code null}. For a generic class, this is the
	 * raw type. If the type arguments exist, but are not known, use {@link #withUnknownArguments(Class)}.
	 */
	public static JavaType of(@Nullable Class<?> clazz) {
		return clazz == null ? NULL_TYPE : CLASS_TYPES.get(clazz);
	}

	/**
	 * Returns the type for a type of the reflection API, e.g. {@code field.getGenericType()}. Type variables are not
	 * known, so they are replaced by their bounds.
	 */
	public static JavaType of(Type type) {
		return GenericTypes.substitute(type, Collections.emptyMap());
	}

	/**
	 * Returns the type of an object of which only the class is known. Its type arguments are {@code ?}. In contrast to
	 * a raw type, the members keep their type arguments: a method that returns {@code List<String>} does so
	 * regardless of the type arguments of its class.
	 */
	public static JavaType withUnknownArguments(@Nullable Class<?> clazz) {
		return clazz == null ? NULL_TYPE : TYPES_WITH_UNKNOWN_ARGUMENTS.get(clazz);
	}

	/**
	 * Returns e.g. {@code List<String>} for {@code parameterized(List.class, String.class)}
	 *
	 * @throws IllegalArgumentException if the class does not have as many type parameters or if an argument is primitive
	 */
	public static JavaType parameterized(Class<?> clazz, Class<?>... typeArguments) {
		List<JavaType> types = new ArrayList<>();
		for (Class<?> typeArgument : typeArguments) {
			types.add(of(typeArgument));
		}
		return parameterized(clazz, types);
	}

	/**
	 * Like {@link #parameterized(Class, Class[])}, but for type arguments that have type arguments themselves or are
	 * wildcards
	 */
	public static JavaType parameterized(Class<?> clazz, List<JavaType> typeArguments) {
		int numParameters = clazz.getTypeParameters().length;
		if (numParameters != typeArguments.size()) {
			throw new IllegalArgumentException("Class '" + clazz.getName() + "' has " + numParameters + " type parameters, but " + typeArguments.size() + " type arguments were given");
		}
		for (JavaType typeArgument : typeArguments) {
			if (typeArgument.isPrimitive()) {
				throw new IllegalArgumentException("Type arguments must not be primitive: " + typeArgument.getName());
			}
		}
		return new ClassType(clazz, typeArguments, null, Collections.emptyMap());
	}

	/**
	 * Returns the type argument {@code ? extends upperBound}
	 */
	public static JavaType wildcardExtends(JavaType upperBound) {
		return new Wildcard(upperBound, null);
	}

	/**
	 * Returns the type argument {@code ? super lowerBound}
	 */
	public static JavaType wildcardSuper(JavaType lowerBound) {
		return new Wildcard(null, lowerBound);
	}

	/**
	 * Returns the type of an array with elements of type {@code componentType}
	 */
	public static JavaType arrayOf(JavaType componentType) {
		Class<?> componentClass = componentType.toClass() == null ? Object.class : componentType.toClass();
		Class<?> arrayClass = Array.newInstance(componentClass, 0).getClass();
		return new ClassType(arrayClass, Collections.emptyList(), componentType, Collections.emptyMap());
	}
}
