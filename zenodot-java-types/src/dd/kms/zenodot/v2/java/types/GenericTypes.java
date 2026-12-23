package dd.kms.zenodot.v2.java.types;

import java.lang.reflect.*;
import java.util.*;

/**
 * Everything Zenodot knows about generics: which type a member has for given type arguments of its class.<br>
 * <br>
 * <b>Example:</b> The method {@code get} of {@code List<E>} returns {@code E}. For the target
 * {@code List<Channel>}, {@link #getMemberType} replaces {@code E} by {@code Channel}.<br>
 * <br>
 * Types are never rejected here. A type variable that is not known is replaced by its bound, or by a wildcard if it is a
 * type argument. If a type variable has several bounds, only the first one is considered. The type variables of a method
 * like {@code R} in {@code <R> Stream<R> map(…)} are inferred by {@link TypeInference}.
 */
public final class GenericTypes
{
	/**
	 * The type variables of the enclosing classes and methods. Determining them is slow compared to an evaluation.
	 */
	private static final ClassValue<List<TypeVariable<?>>>	OUTER_TYPE_VARIABLES	= new ClassValue<List<TypeVariable<?>>>()
	{
		@Override
		protected List<TypeVariable<?>> computeValue(Class<?> clazz) {
			return getOuterTypeVariables(clazz);
		}
	};

	/**
	 * Returns the type of a member (the type of a field, or the return type or the type of a parameter of a method) of
	 * an object of type {@code targetType}. The members of a raw type are erased (JLS 4.8).
	 *
	 * @param declaringClass	the class that declares the member: the class of {@code targetType} or a super type
	 * @param memberType		the type as declared, e.g. {@code method.getGenericReturnType()}
	 */
	public static JavaType getMemberType(JavaType targetType, Class<?> declaringClass, Type memberType) {
		if (memberType instanceof Class) {
			return JavaTypes.of((Class<?>) memberType);
		}
		JavaType declaringType = asSuper(targetType, declaringClass);
		return isRaw(declaringType) ? JavaTypes.of(getErasure(memberType)) : substitute(memberType, getBindings(declaringType));
	}

	/**
	 * Returns the type of the parameters of a lambda or method reference whose target type is {@code functionalInterface}.
	 * Wildcards are replaced by their bounds (JLS 9.9): the parameters for a {@code Comparator<? super Channel>} are
	 * {@code Channel}s.
	 */
	public static List<JavaType> getFunctionParameterTypes(JavaType functionalInterface, Method functionalMethod) {
		JavaType functionType = getFunctionType(functionalInterface);
		List<JavaType> parameterTypes = new ArrayList<>();
		for (Type parameterType : functionalMethod.getGenericParameterTypes()) {
			parameterTypes.add(getMemberType(functionType, functionalMethod.getDeclaringClass(), parameterType));
		}
		return parameterTypes;
	}

	/**
	 * Returns the type that a lambda or method reference with the target type {@code functionalInterface} must return,
	 * see {@link #getFunctionParameterTypes}
	 */
	public static JavaType getFunctionReturnType(JavaType functionalInterface, Method functionalMethod) {
		return getMemberType(getFunctionType(functionalInterface), functionalMethod.getDeclaringClass(), functionalMethod.getGenericReturnType());
	}

	private static JavaType getFunctionType(JavaType functionalInterface) {
		Class<?> clazz = functionalInterface.toClass();
		if (clazz == null || functionalInterface.getTypeArguments().isEmpty()) {
			return functionalInterface;
		}
		Map<TypeVariable<?>, JavaType> bindings = getBindings(functionalInterface);
		List<JavaType> typeArguments = new ArrayList<>();
		for (TypeVariable<?> typeParameter : clazz.getTypeParameters()) {
			JavaType typeArgument = bindings.get(typeParameter);
			JavaType lowerBound = typeArgument instanceof Wildcard ? ((Wildcard) typeArgument).getLowerBound() : null;
			typeArguments.add(toValueType(lowerBound != null ? lowerBound : typeArgument));
		}
		return new ClassType(clazz, typeArguments, null, getOuterBindings(functionalInterface));
	}

	/**
	 * Returns the type of the elements of an {@code Iterable}, or {@code Object} if they are not known
	 */
	public static JavaType getElementType(JavaType iterableType) {
		JavaType iterable = asSuper(iterableType, Iterable.class);
		List<JavaType> typeArguments = iterable.getTypeArguments();
		return typeArguments.isEmpty() ? JavaTypes.OBJECT : toValueType(typeArguments.get(0));
	}

	/**
	 * Returns the type of an object with the class {@code runtimeClass} that is declared as {@code declaredType}, e.g.
	 * {@code ArrayList<Channel>} for an {@code ArrayList} declared as {@code List<Channel>}. Type arguments that the
	 * declared type does not determine are {@code ?}.<br>
	 * The class may also use type variables of its enclosing classes and methods. E.g., {@code TreeMap.EntrySet} is not
	 * generic, but its elements are entries with the type arguments of the {@code TreeMap}.
	 */
	public static JavaType getRuntimeType(JavaType declaredType, Class<?> runtimeClass) {
		if (runtimeClass.isArray() && declaredType.getComponentType() != null) {
			return JavaTypes.arrayOf(getRuntimeType(declaredType.getComponentType(), runtimeClass.getComponentType()));
		}
		Class<?> declaredClass = declaredType.toClass();
		if (declaredClass == null || declaredType.getTypeArguments().isEmpty() && getOuterBindings(declaredType).isEmpty()) {
			return JavaTypes.withUnknownArguments(runtimeClass);
		}
		if (declaredClass == runtimeClass) {
			return declaredType;
		}
		// view the runtime class as declared class to find out which of its type variables are the declared type arguments
		List<JavaType> unknownArguments = new ArrayList<>();
		for (int i = 0; i < runtimeClass.getTypeParameters().length; i++) {
			unknownArguments.add(new Unknown());
		}
		Map<TypeVariable<?>, JavaType> unknownBindings = new HashMap<>();
		for (TypeVariable<?> typeVariable : OUTER_TYPE_VARIABLES.get(runtimeClass)) {
			unknownBindings.put(typeVariable, new Unknown());
		}
		JavaType declaredView = asSuper(new ClassType(runtimeClass, unknownArguments, null, unknownBindings), declaredClass);
		if (isRaw(declaredView)) {
			// e.g. the class of a lambda, which implements Comparator without type arguments
			return new ClassType(runtimeClass, unknownArguments.isEmpty() ? unknownArguments : JavaTypes.withUnknownArguments(runtimeClass).getTypeArguments(), null, getBindings(declaredType));
		}
		Map<JavaType, JavaType> solution = new IdentityHashMap<>();
		solve(declaredView, declaredType, solution);
		List<JavaType> typeArguments = new ArrayList<>();
		for (JavaType unknown : unknownArguments) {
			typeArguments.add(solution.getOrDefault(unknown, JavaTypes.WILDCARD));
		}
		Map<TypeVariable<?>, JavaType> outerBindings = new HashMap<>();
		unknownBindings.forEach((typeVariable, unknown) -> {
			if (solution.containsKey(unknown)) {
				outerBindings.put(typeVariable, solution.get(unknown));
			}
		});
		return new ClassType(runtimeClass, typeArguments, null, outerBindings);
	}

	private static List<TypeVariable<?>> getOuterTypeVariables(Class<?> clazz) {
		List<TypeVariable<?>> typeVariables = new ArrayList<>();
		try {
			for (Class<?> c = clazz; c != null; c = c.getEnclosingClass()) {
				if (c != clazz) {
					typeVariables.addAll(Arrays.asList(c.getTypeParameters()));
				}
				Executable enclosingExecutable = c.getEnclosingMethod() != null ? c.getEnclosingMethod() : c.getEnclosingConstructor();
				if (enclosingExecutable != null) {
					typeVariables.addAll(Arrays.asList(enclosingExecutable.getTypeParameters()));
				}
			}
		} catch (LinkageError | InternalError e) {
			// e.g. obfuscated classes whose enclosing method does not exist: the type variables found so far must do
		}
		return typeVariables;
	}

	private static void solve(JavaType type, JavaType knownType, Map<JavaType, JavaType> solution) {
		if (type instanceof Unknown) {
			solution.put(type, knownType);
			return;
		}
		List<JavaType> typeArguments = type.getTypeArguments();
		List<JavaType> knownTypeArguments = knownType.getTypeArguments();
		if (type.toClass() != knownType.toClass() || typeArguments.size() != knownTypeArguments.size()) {
			return;
		}
		for (int i = 0; i < typeArguments.size(); i++) {
			solve(typeArguments.get(i), knownTypeArguments.get(i), solution);
		}
	}

	/**
	 * A type argument that {@link #getRuntimeType} determines. Each instance only equals itself.
	 */
	private static final class Unknown implements JavaType
	{
		@Override
		public Class<?> toClass() {
			return Object.class;
		}

		@Override
		public String getName() {
			return "?";
		}
	}

	/**
	 * Returns the super type of {@code type} with the class {@code superClass}, e.g. {@code Collection<String>} for
	 * {@code List<String>}. If {@code superClass} is no super type, then its type arguments are unknown.
	 */
	public static JavaType asSuper(JavaType type, Class<?> superClass) {
		Class<?> clazz = type.toClass();
		if (clazz == superClass) {
			return type;
		}
		if (clazz == null || !superClass.isAssignableFrom(clazz)) {
			return JavaTypes.withUnknownArguments(superClass);
		}
		List<Type> superTypes = new ArrayList<>();
		if (clazz.getGenericSuperclass() != null) {
			superTypes.add(clazz.getGenericSuperclass());
		}
		superTypes.addAll(Arrays.asList(clazz.getGenericInterfaces()));
		for (Type superType : superTypes) {
			Class<?> directSuperClass = getErasure(superType);
			if (superClass.isAssignableFrom(directSuperClass)) {
				// the super types of a raw type are raw as well (JLS 4.8)
				JavaType directSuperType = isRaw(type) ? JavaTypes.of(directSuperClass)
					: superType instanceof Class ? getRawSuperType(directSuperClass, getOuterBindings(type))
					: substitute(superType, getBindings(type));
				return asSuper(directSuperType, superClass);
			}
		}
		// Object as super type of an interface, or the super type of an array
		return JavaTypes.of(superClass);
	}

	/**
	 * Returns the type of a super class that is declared without type arguments. {@link #getRuntimeType} may know them.
	 */
	private static JavaType getRawSuperType(Class<?> clazz, Map<TypeVariable<?>, JavaType> bindings) {
		List<TypeVariable<?>> typeParameters = Arrays.asList(clazz.getTypeParameters());
		if (typeParameters.isEmpty() || !bindings.keySet().containsAll(typeParameters)) {
			return JavaTypes.of(clazz);
		}
		List<JavaType> typeArguments = new ArrayList<>();
		for (TypeVariable<?> typeParameter : typeParameters) {
			typeArguments.add(bindings.get(typeParameter));
		}
		return new ClassType(clazz, typeArguments, null, Collections.emptyMap());
	}

	/**
	 * Returns the type a value has if {@code type} is a type argument: the upper bound of a wildcard, otherwise the
	 * type itself
	 */
	static JavaType toValueType(JavaType type) {
		return type instanceof Wildcard ? ((Wildcard) type).getUpperBound() : type;
	}

	static boolean isRaw(JavaType type) {
		Class<?> clazz = type.toClass();
		return clazz != null && clazz.getTypeParameters().length > 0 && type.getTypeArguments().isEmpty();
	}

	static Map<TypeVariable<?>, JavaType> getOuterBindings(JavaType type) {
		return type instanceof ClassType ? ((ClassType) type).getOuterBindings() : Collections.emptyMap();
	}

	/*
	 * Substitution of type variables
	 */

	/**
	 * Maps the type parameters of the class and of the enclosing classes to the type arguments
	 */
	static Map<TypeVariable<?>, JavaType> getBindings(JavaType type) {
		Class<?> clazz = type.toClass();
		List<JavaType> typeArguments = type.getTypeArguments();
		Map<TypeVariable<?>, JavaType> outerBindings = getOuterBindings(type);
		if (clazz == null || typeArguments.isEmpty()) {
			return outerBindings;
		}
		Map<TypeVariable<?>, JavaType> bindings = new HashMap<>(outerBindings);
		TypeVariable<?>[] typeParameters = clazz.getTypeParameters();
		for (int i = 0; i < typeArguments.size(); i++) {
			bindings.put(typeParameters[i], typeArguments.get(i));
		}
		for (TypeVariable<?> typeParameter : typeParameters) {
			bindings.computeIfPresent(typeParameter, (parameter, typeArgument) -> addDeclaredBound(typeArgument, parameter, bindings));
		}
		return bindings;
	}

	/**
	 * A wildcard also has the bound that the class declares for its type parameter: for
	 * {@code Box<T extends Number>}, the value of a {@code Box<?>} is a {@code Number} (capture conversion, JLS 5.1.10).
	 */
	private static JavaType addDeclaredBound(JavaType typeArgument, TypeVariable<?> typeParameter, Map<TypeVariable<?>, JavaType> bindings) {
		if (!(typeArgument instanceof Wildcard) || getErasure(typeParameter) == Object.class) {
			return typeArgument;
		}
		Wildcard wildcard = (Wildcard) typeArgument;
		if (TypeInference.isOpen(wildcard)) {
			// the open type variable must not get lost
			return typeArgument;
		}
		Class<?> upperClass = wildcard.getUpperBound().toClass();
		boolean isDeclaredBoundMoreSpecific = upperClass != null && upperClass != getErasure(typeParameter) && upperClass.isAssignableFrom(getErasure(typeParameter));
		return isDeclaredBoundMoreSpecific
			? new Wildcard(getBound(typeParameter, bindings, Collections.emptySet()), wildcard.getLowerBound())
			: wildcard;
	}

	/**
	 * Returns the type of a value declared as {@code type}, with its type variables replaced
	 */
	static JavaType substitute(Type type, Map<TypeVariable<?>, JavaType> bindings) {
		return toValueType(substitute(type, bindings, Collections.emptySet()));
	}

	/**
	 * Replaces the type variables. The result can be a wildcard.
	 *
	 * @param visitedVariables	the type variables whose bounds are being resolved. A bound can refer to its own variable,
	 *							e.g. {@code E extends Enum<E>}.
	 */
	static JavaType substitute(Type type, Map<TypeVariable<?>, JavaType> bindings, Set<TypeVariable<?>> visitedVariables) {
		if (type instanceof Class) {
			return JavaTypes.of((Class<?>) type);
		}
		if (type instanceof ParameterizedType) {
			ParameterizedType parameterizedType = (ParameterizedType) type;
			List<JavaType> typeArguments = new ArrayList<>();
			for (Type typeArgument : parameterizedType.getActualTypeArguments()) {
				typeArguments.add(substitute(typeArgument, bindings, visitedVariables));
			}
			Type ownerType = parameterizedType.getOwnerType();
			return new ClassType(getErasure(type), typeArguments, null,
				ownerType instanceof ParameterizedType ? getBindings(substitute(ownerType, bindings, visitedVariables)) : Collections.emptyMap());
		}
		if (type instanceof GenericArrayType) {
			Type componentType = ((GenericArrayType) type).getGenericComponentType();
			return JavaTypes.arrayOf(toValueType(substitute(componentType, bindings, visitedVariables)));
		}
		if (type instanceof WildcardType) {
			WildcardType wildcardType = (WildcardType) type;
			Type[] lowerBounds = wildcardType.getLowerBounds();
			return lowerBounds.length > 0
				? JavaTypes.wildcardSuper(substitute(lowerBounds[0], bindings, visitedVariables))
				: createUpperBoundedWildcard(substitute(wildcardType.getUpperBounds()[0], bindings, visitedVariables));
		}
		if (type instanceof TypeVariable) {
			TypeVariable<?> typeVariable = (TypeVariable<?>) type;
			JavaType binding = bindings.get(typeVariable);
			return binding != null ? binding : createUpperBoundedWildcard(getBound(typeVariable, bindings, visitedVariables));
		}
		throw new IllegalArgumentException("Unsupported type: " + type);
	}

	private static JavaType createUpperBoundedWildcard(JavaType bound) {
		JavaType upperBound = toValueType(bound);
		return upperBound.equals(JavaTypes.OBJECT) ? JavaTypes.WILDCARD : JavaTypes.wildcardExtends(upperBound);
	}

	private static JavaType getBound(TypeVariable<?> typeVariable, Map<TypeVariable<?>, JavaType> bindings, Set<TypeVariable<?>> visitedVariables) {
		if (visitedVariables.contains(typeVariable)) {
			return JavaTypes.OBJECT;
		}
		Set<TypeVariable<?>> newVisitedVariables = new HashSet<>(visitedVariables);
		newVisitedVariables.add(typeVariable);
		return toValueType(substitute(typeVariable.getBounds()[0], bindings, newVisitedVariables));
	}

	static Class<?> getErasure(Type type) {
		if (type instanceof Class) {
			return (Class<?>) type;
		}
		if (type instanceof ParameterizedType) {
			return (Class<?>) ((ParameterizedType) type).getRawType();
		}
		if (type instanceof GenericArrayType) {
			return Array.newInstance(getErasure(((GenericArrayType) type).getGenericComponentType()), 0).getClass();
		}
		if (type instanceof TypeVariable) {
			return getErasure(((TypeVariable<?>) type).getBounds()[0]);
		}
		throw new IllegalArgumentException("Unsupported type: " + type);
	}
}
