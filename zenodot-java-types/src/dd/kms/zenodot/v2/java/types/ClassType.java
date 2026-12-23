package dd.kms.zenodot.v2.java.types;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.lang.reflect.TypeVariable;
import java.util.*;
import java.util.stream.Collectors;

/**
 * A class, interface, array, primitive type or the null type
 */
final class ClassType implements JavaType
{
	/**
	 * Statements such as {@code var b = Map.of(a, a)} can double the size of a type each time. The type arguments of a type
	 * with more parts are unknown. Types in practice are much smaller.
	 */
	private static final int					MAX_SIZE	= 500;

	@Nullable
	private final Class<?>						clazz;
	private final List<JavaType>				typeArguments;
	/**
	 * Only set for arrays whose elements have a type that their class does not describe, e.g. {@code List<String>[]}
	 */
	@Nullable
	private final JavaType						componentType;
	/**
	 * The type variables of the enclosing classes and methods, as far as they are known. The members of an inner class can
	 * use them, e.g. those of {@code Outer<String>.Inner} the type parameters of {@code Outer}.
	 */
	private final Map<TypeVariable<?>, JavaType>	outerBindings;
	/**
	 * Types are used as cache keys
	 */
	private final int							hashCode;
	/**
	 * The number of types this type consists of
	 */
	private final int							size;

	ClassType(@Nullable Class<?> clazz, List<JavaType> typeArguments, @Nullable JavaType componentType, Map<TypeVariable<?>, JavaType> outerBindings) {
		this.clazz = clazz;
		int numParts = typeArguments.stream().mapToInt(ClassType::getSize).sum() + outerBindings.values().stream().mapToInt(ClassType::getSize).sum();
		if (numParts > MAX_SIZE) {
			typeArguments = Collections.nCopies(typeArguments.size(), JavaTypes.WILDCARD);
			outerBindings = Collections.emptyMap();
			numParts = typeArguments.size();
		}
		this.size = 1 + numParts + (componentType == null ? 0 : getSize(componentType));
		this.typeArguments = typeArguments.isEmpty() ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(typeArguments));
		this.componentType = componentType;
		this.outerBindings = outerBindings.isEmpty() ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(outerBindings));
		this.hashCode = Objects.hash(clazz, typeArguments);
	}

	private static int getSize(JavaType type) {
		if (type instanceof ClassType) {
			return ((ClassType) type).size;
		}
		if (type instanceof Wildcard) {
			JavaType lowerBound = ((Wildcard) type).getLowerBound();
			return 1 + getSize(((Wildcard) type).getUpperBound()) + (lowerBound == null ? 0 : getSize(lowerBound));
		}
		return 1;
	}

	@Override
	@Nullable
	public Class<?> toClass() {
		return clazz;
	}

	@Override
	public List<JavaType> getTypeArguments() {
		return typeArguments;
	}

	@Override
	@Nullable
	public JavaType getComponentType() {
		return componentType != null ? componentType : JavaType.super.getComponentType();
	}

	/**
	 * Returns {@code null} if the class describes the type of the elements completely
	 */
	@Nullable
	JavaType getGenericComponentType() {
		return componentType;
	}

	Map<TypeVariable<?>, JavaType> getOuterBindings() {
		return outerBindings;
	}

	@Override
	public String getName() {
		if (clazz == null) {
			return "null";
		}
		if (clazz.isArray()) {
			return getComponentType().getName() + "[]";
		}
		String name = clazz.getName().replace('$', '.');
		return typeArguments.isEmpty()
			? name
			: name + typeArguments.stream().map(JavaType::getName).collect(Collectors.joining(", ", "<", ">"));
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) return true;
		if (o == null || getClass() != o.getClass()) return false;
		ClassType that = (ClassType) o;
		return Objects.equals(clazz, that.clazz)
			&& typeArguments.equals(that.typeArguments)
			&& Objects.equals(getComponentType(), that.getComponentType())
			&& outerBindings.equals(that.outerBindings);
	}

	@Override
	public int hashCode() {
		return hashCode;
	}

	@Override
	public String toString() {
		return getName();
	}
}
