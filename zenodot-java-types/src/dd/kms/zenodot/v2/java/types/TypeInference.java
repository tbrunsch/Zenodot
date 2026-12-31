package dd.kms.zenodot.v2.java.types;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.lang.invoke.MethodType;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.UnaryOperator;

/**
 * Infers the type arguments of calls of generic methods and of the diamond operator, like Java does (JLS 18), but
 * without its full algorithm.<br>
 * <br>
 * <b>Example:</b> {@code names.stream().map(s -> s.length())} calls {@code <R> Stream<R> map(Function<? super T, ? extends R>)}.
 * <ol>
 *     <li>{@link #openCall} replaces {@code R} by an open type variable.</li>
 *     <li>Everything that is known about the call adds conditions to it with {@link #addAssignment} and {@link #addEqual}:
 *     the expected type, the arguments, and the parameters and results of lambdas. Here, the {@code Integer} that the
 *     lambda returns must fit {@code R}.</li>
 *     <li>{@link #close} determines the type {@code Stream<Integer>} of the call.</li>
 * </ol>
 * There are three kinds of conditions: the type argument is <i>exactly</i> a type, <i>at least</i> a type (the type
 * must fit it) or <i>at most</i> a type (it must fit the type). They are considered in this order. If they contradict each
 * other, or if there are none, the type argument is unknown. It is never an error.<br>
 * <br>
 * If a call is an argument of another generic call, its variables stay open until the type of the outer call is
 * determined: in {@code mapping(c -> c.getMean(), toList())}, the elements of the list only follow from the lambda.<br>
 * <br>
 * Differences to Java: only the first of several bounds of a type variable is considered, and the common type of several
 * types is a single class or interface: {@code Number} for {@code Arrays.asList(1, 2.5)}.<br>
 * <br>
 * Open types change while conditions are added, so they must neither be cached nor be used by several threads.
 */
public final class TypeInference
{
	/**
	 * A type variable with a bound that refers to itself can have conditions without end. That many conditions do not
	 * occur in practice.
	 */
	private static final int	MAX_NUM_CONDITIONS	= 100;

	/**
	 * Variables that depend on each other in a cycle can be solved in any order, and there are exponentially many. Real calls
	 * need far less. Beyond this number, variables are unknown.
	 */
	private static final int	MAX_NUM_SOLVED_VARIABLES	= 1000;

	/*
	 * Opening type variables
	 */

	/**
	 * Returns the types of a call with an open type variable for each type parameter of the method or constructor
	 *
	 * @param parameterTypes	the generic parameter types of the executable
	 * @param targetType		the type an instance method is called on or a constructor creates, or {@code null} for a
	 *							static method. For the diamond operator it is the result of {@link #openTypeArguments}.
	 */
	public static CallTypes openCall(Executable executable, Type[] parameterTypes, @Nullable JavaType targetType) {
		return openCall(executable, parameterTypes, targetType, Collections.emptyList());
	}

	/**
	 * Like {@link #openCall(Executable, Type[], JavaType)}, but for a call with explicit type arguments like
	 * {@code Collections.<String>emptyList()}
	 *
	 * @param typeArguments		one for each type parameter of the executable, or empty if they must be inferred
	 */
	public static CallTypes openCall(Executable executable, Type[] parameterTypes, @Nullable JavaType targetType, List<JavaType> typeArguments) {
		Class<?> declaringClass = executable.getDeclaringClass();
		JavaType declaringType = targetType == null ? null : GenericTypes.asSuper(targetType, declaringClass);
		Map<TypeVariable<?>, JavaType> bindings = new HashMap<>();
		boolean raw = declaringType != null && GenericTypes.isRaw(declaringType);
		if (declaringType != null) {
			bindings.putAll(GenericTypes.getBindings(declaringType));
		}
		if (!raw) {
			TypeVariable<?>[] typeParameters = executable.getTypeParameters();
			if (typeArguments.isEmpty()) {
				open(typeParameters, bindings);
			} else {
				for (int i = 0; i < typeParameters.length; i++) {
					bindings.put(typeParameters[i], typeArguments.get(i));
				}
			}
		}
		List<JavaType> types = new ArrayList<>();
		for (Type parameterType : parameterTypes) {
			types.add(getType(parameterType, bindings, raw));
		}
		JavaType returnType = executable instanceof Method
			? getType(((Method) executable).getGenericReturnType(), bindings, raw)
			: targetType != null ? targetType : JavaTypes.withUnknownArguments(declaringClass);
		return new CallTypes(types, returnType, !raw);
	}

	private static JavaType getType(Type type, Map<TypeVariable<?>, JavaType> bindings, boolean raw) {
		return raw ? JavaTypes.of(GenericTypes.getErasure(type)) : GenericTypes.substitute(type, bindings);
	}

	/**
	 * Returns the type that {@code new clazz<>(…)} creates, with open type arguments
	 */
	public static JavaType openTypeArguments(Class<?> clazz) {
		TypeVariable<?>[] typeParameters = clazz.getTypeParameters();
		Map<TypeVariable<?>, JavaType> bindings = new HashMap<>();
		open(typeParameters, bindings);
		List<JavaType> typeArguments = new ArrayList<>();
		for (TypeVariable<?> typeParameter : typeParameters) {
			typeArguments.add(bindings.get(typeParameter));
		}
		return typeArguments.isEmpty() ? JavaTypes.of(clazz) : new ClassType(clazz, typeArguments, null, Collections.emptyMap());
	}

	private static void open(TypeVariable<?>[] typeParameters, Map<TypeVariable<?>, JavaType> bindings) {
		for (TypeVariable<?> typeParameter : typeParameters) {
			bindings.put(typeParameter, new OpenType(typeParameter));
		}
		for (TypeVariable<?> typeParameter : typeParameters) {
			Type bound = typeParameter.getBounds()[0];
			if (bound != Object.class) {
				OpenType openType = (OpenType) bindings.get(typeParameter);
				openType.declaredBound = GenericTypes.substitute(bound, bindings);
				openType.upperBounds.add(openType.declaredBound);
			}
		}
	}

	/**
	 * Returns the type of an expression with several possible results, e.g. {@code b ? asList(1) : emptyList()}: an open type
	 * that is at least each of the types. If the expression is an argument of a generic call, all results thus add
	 * conditions to that call.
	 */
	public static JavaType join(List<JavaType> types) {
		OpenType result = new OpenType(null);
		types.forEach(type -> addAssignment(type, result));
		return result;
	}

	/*
	 * Conditions
	 */

	/**
	 * Adds the conditions that follow from a value of type {@code source} being assigned to {@code target}, e.g. an argument
	 * to a parameter. Whether it can be assigned at all is not checked.
	 */
	public static void addAssignment(JavaType source, JavaType target) {
		JavaType s = dereference(source);
		JavaType t = dereference(target);
		if (s == t || s.isNullType() || t.isNullType() || isUnknown(s) || isUnknown(t)) {
			return;
		}
		s = GenericTypes.toValueType(s);
		t = GenericTypes.toValueType(t);
		if (s instanceof OpenType || t instanceof OpenType) {
			addBound(s, t);
			return;
		}
		if (t.isPrimitive()) {
			return;
		}
		s = box(s);
		if (t.getComponentType() != null) {
			if (s.getComponentType() != null && !s.getComponentType().isPrimitive()) {
				addAssignment(s.getComponentType(), t.getComponentType());
			}
			return;
		}
		if (t.getTypeArguments().isEmpty() || !t.toClass().isAssignableFrom(s.toClass())) {
			return;
		}
		List<JavaType> sourceArguments = GenericTypes.asSuper(s, t.toClass()).getTypeArguments();
		List<JavaType> targetArguments = t.getTypeArguments();
		if (sourceArguments.size() != targetArguments.size()) {
			// raw type
			return;
		}
		for (int i = 0; i < sourceArguments.size(); i++) {
			addContainment(dereference(sourceArguments.get(i)), dereference(targetArguments.get(i)));
		}
	}

	private static void addBound(JavaType source, JavaType target) {
		if (target.isPrimitive() || !(source instanceof OpenType) && source.toClass() == void.class) {
			// a primitive target converts the value, so it says nothing about its type
			return;
		}
		JavaType s = source instanceof OpenType ? source : box(source);
		if (target instanceof OpenType) {
			OpenType openTarget = (OpenType) target;
			if (addCondition(openTarget.lowerBounds, s)) {
				copy(openTarget.upperBounds).forEach(upperBound -> addAssignment(s, upperBound));
				copy(openTarget.exactTypes).forEach(exactType -> addAssignment(s, exactType));
			}
		}
		if (s instanceof OpenType) {
			OpenType openSource = (OpenType) s;
			if (addCondition(openSource.upperBounds, target)) {
				copy(openSource.lowerBounds).forEach(lowerBound -> addAssignment(lowerBound, target));
				copy(openSource.exactTypes).forEach(exactType -> addAssignment(exactType, target));
			}
		}
	}

	/**
	 * Adds the conditions for the type argument {@code source} being allowed for the type argument {@code target} (JLS 4.5.1)
	 */
	private static void addContainment(JavaType source, JavaType target) {
		if (isUnknown(source) || isUnknown(target)) {
			return;
		}
		if (!(target instanceof Wildcard)) {
			addEqual(source, target);
			return;
		}
		JavaType targetLowerBound = ((Wildcard) target).getLowerBound();
		if (targetLowerBound == null) {
			addAssignment(source, ((Wildcard) target).getUpperBound());
			return;
		}
		JavaType sourceLowerBound = source instanceof Wildcard ? ((Wildcard) source).getLowerBound() : source;
		if (sourceLowerBound != null) {
			addAssignment(targetLowerBound, sourceLowerBound);
		}
	}

	/**
	 * Adds the conditions that follow from two types being equal, e.g. the declared type of a lambda parameter and that of
	 * the functional interface
	 */
	public static void addEqual(JavaType type1, JavaType type2) {
		JavaType t1 = dereference(type1);
		JavaType t2 = dereference(type2);
		if (t1 == t2 || isUnknown(t1) || isUnknown(t2)) {
			return;
		}
		if (t1 instanceof OpenType || t2 instanceof OpenType) {
			addExactType(t1, t2);
			addExactType(t2, t1);
			return;
		}
		List<JavaType> typeArguments1 = t1.getTypeArguments();
		List<JavaType> typeArguments2 = t2.getTypeArguments();
		if (t1 instanceof Wildcard || t2 instanceof Wildcard || t1.toClass() != t2.toClass() || typeArguments1.size() != typeArguments2.size()) {
			return;
		}
		for (int i = 0; i < typeArguments1.size(); i++) {
			addEqual(typeArguments1.get(i), typeArguments2.get(i));
		}
	}

	private static void addExactType(JavaType type, JavaType exactType) {
		if (!(type instanceof OpenType) || exactType.isPrimitive()) {
			return;
		}
		OpenType openType = (OpenType) type;
		if (addCondition(openType.exactTypes, exactType)) {
			copy(openType.exactTypes).forEach(otherType -> addEqual(otherType, exactType));
			copy(openType.lowerBounds).forEach(lowerBound -> addAssignment(lowerBound, exactType));
			copy(openType.upperBounds).forEach(upperBound -> addAssignment(exactType, upperBound));
		}
	}

	private static boolean addCondition(List<JavaType> conditions, JavaType type) {
		return conditions.size() < MAX_NUM_CONDITIONS && !conditions.contains(type) && conditions.add(type);
	}

	/**
	 * Adding a condition can lead to further conditions for the same variable
	 */
	private static List<JavaType> copy(List<JavaType> conditions) {
		return new ArrayList<>(conditions);
	}

	/*
	 * Results
	 */

	/**
	 * Returns whether the type contains type variables that are still open
	 */
	public static boolean isOpen(JavaType type) {
		JavaType t = dereference(type);
		if (t instanceof OpenType) {
			return true;
		}
		if (t instanceof Wildcard) {
			JavaType lowerBound = ((Wildcard) t).getLowerBound();
			return isOpen(((Wildcard) t).getUpperBound()) || lowerBound != null && isOpen(lowerBound);
		}
		JavaType componentType = getGenericComponentType(t);
		return componentType != null && isOpen(componentType) || t.getTypeArguments().stream().anyMatch(TypeInference::isOpen);
	}

	/**
	 * Returns whether the type itself is an open type variable, not only a type argument of it
	 */
	public static boolean isOpenVariable(JavaType type) {
		return dereference(type) instanceof OpenType;
	}

	/**
	 * Returns the type of a lambda parameter. If it is known, it must not change anymore, because the body of the lambda
	 * relies on it.
	 */
	public static JavaType closeIfKnown(JavaType type) {
		return isKnown(type) ? close(type) : getType(type);
	}

	/**
	 * Returns whether there are conditions that determine all type variables in the type
	 */
	public static boolean isKnown(JavaType type) {
		JavaType t = dereference(type);
		if (t instanceof OpenType) {
			return solve((OpenType) t, false) != null;
		}
		if (t instanceof Wildcard) {
			JavaType lowerBound = ((Wildcard) t).getLowerBound();
			return isKnown(((Wildcard) t).getUpperBound()) && (lowerBound == null || isKnown(lowerBound));
		}
		JavaType componentType = getGenericComponentType(t);
		return (componentType == null || isKnown(componentType)) && t.getTypeArguments().stream().allMatch(TypeInference::isKnown);
	}

	/**
	 * Returns the type with its open type variables replaced by what is known at the moment. More conditions can still be
	 * added.
	 */
	public static JavaType getType(JavaType type) {
		return containsVariables(type) ? replace(type, false) : type;
	}

	/**
	 * Returns what is known about a type that an argument of the call must fit. In contrast to {@link #getType}, the other
	 * arguments do not restrict it: in {@code Arrays.asList(1, 2.5)}, no {@code Integer} is expected as second argument.
	 * Hence, it depends on the position of a type variable {@code T} which conditions matter:
	 * <ul>
	 *     <li>{@code T} and {@code ? extends T}: the types that {@code T} must fit, including its declared bound</li>
	 *     <li>{@code ? super T}: the types that must fit {@code T}</li>
	 *     <li>{@code List<T>}: both, as wildcard. If {@code T} is at least a {@code Channel}, this is
	 *     {@code List<? super Channel>}.</li>
	 * </ul>
	 */
	public static JavaType getExpectedType(JavaType type) {
		JavaType t = dereference(type);
		if (!containsVariables(t)) {
			return t;
		}
		if (t instanceof OpenType) {
			JavaType bound = getExpectedBound((OpenType) t);
			return bound != null ? bound : JavaTypes.OBJECT;
		}
		return GenericTypes.toValueType(getExpectedTypeArgument(t));
	}

	private static JavaType getExpectedTypeArgument(JavaType type) {
		JavaType t = dereference(type);
		if (!containsVariables(t)) {
			return t;
		}
		if (t instanceof OpenType) {
			OpenType openType = (OpenType) t;
			if (!openType.exactTypes.isEmpty()) {
				JavaType exactType = solve(openType, false);
				return exactType != null ? exactType : JavaTypes.WILDCARD;
			}
			JavaType lowerBound = getCommonSuperType(replaceKnownTypes(openType.lowerBounds, false));
			return lowerBound != null ? JavaTypes.wildcardSuper(lowerBound) : createUpperBoundedWildcard(getExpectedBound(openType));
		}
		if (t instanceof Wildcard) {
			JavaType lowerBound = ((Wildcard) t).getLowerBound();
			if (lowerBound == null) {
				return createUpperBoundedWildcard(getExpectedType(((Wildcard) t).getUpperBound()));
			}
			JavaType expectedLowerBound = getExpectedTypeArgument(lowerBound);
			if (expectedLowerBound instanceof Wildcard) {
				expectedLowerBound = ((Wildcard) expectedLowerBound).getLowerBound();
			}
			return expectedLowerBound != null ? JavaTypes.wildcardSuper(expectedLowerBound) : JavaTypes.WILDCARD;
		}
		if (t.getComponentType() != null) {
			return JavaTypes.arrayOf(getExpectedType(t.getComponentType()));
		}
		return replaceTypeArguments(t, TypeInference::getExpectedTypeArgument);
	}

	/**
	 * Returns the most specific type that the type variable must fit, or {@code null} if there is none
	 */
	@Nullable
	private static JavaType getExpectedBound(OpenType openType) {
		if (openType.isBeingSolved) {
			return null;
		}
		if (!openType.exactTypes.isEmpty()) {
			return solve(openType, false);
		}
		openType.isBeingSolved = true;
		openType.solvingDepth = 0;
		try {
			List<JavaType> bounds = new ArrayList<>();
			for (JavaType upperBound : openType.upperBounds) {
				JavaType bound = dereference(upperBound);
				JavaType expectedBound = bound instanceof OpenType ? getExpectedBound((OpenType) bound) : getExpectedType(bound);
				if (expectedBound != null) {
					bounds.add(expectedBound);
				}
			}
			return getMostSpecificType(bounds);
		} finally {
			openType.isBeingSolved = false;
		}
	}

	private static JavaType createUpperBoundedWildcard(@Nullable JavaType bound) {
		return bound == null || bound.equals(JavaTypes.OBJECT) ? JavaTypes.WILDCARD : JavaTypes.wildcardExtends(bound);
	}

	/**
	 * Like {@link #getType}, but determines the type variables for good
	 */
	public static JavaType close(JavaType type) {
		return containsVariables(type) ? replace(type, true) : type;
	}

	private static JavaType replace(JavaType type, boolean fix) {
		return GenericTypes.toValueType(replaceTypeArgument(type, fix));
	}

	/**
	 * Whether the type contains type variables of an inference, open or not. Such types must not be used as cache keys.
	 */
	public static boolean containsVariables(JavaType type) {
		if (type instanceof OpenType) {
			return true;
		}
		if (type instanceof Wildcard) {
			JavaType lowerBound = ((Wildcard) type).getLowerBound();
			return containsVariables(((Wildcard) type).getUpperBound()) || lowerBound != null && containsVariables(lowerBound);
		}
		JavaType componentType = getGenericComponentType(type);
		if (componentType != null && containsVariables(componentType)) {
			return true;
		}
		for (JavaType typeArgument : type.getTypeArguments()) {
			if (containsVariables(typeArgument)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Returns the result as type argument: an unknown type variable is replaced by a wildcard
	 */
	private static JavaType replaceTypeArgument(JavaType type, boolean fix) {
		JavaType t = dereference(type);
		if (!containsVariables(t)) {
			return t;
		}
		if (t instanceof OpenType) {
			OpenType openType = (OpenType) t;
			JavaType solution = solve(openType, fix);
			if (solution != null || openType.declaration == null) {
				return solution != null ? solution : JavaTypes.WILDCARD;
			}
			// the bounds of the declaration, e.g. "? extends Number" for "T extends Number"
			return GenericTypes.substitute(openType.declaration, Collections.emptyMap(), Collections.emptySet());
		}
		if (t instanceof Wildcard) {
			JavaType lowerBound = ((Wildcard) t).getLowerBound();
			if (lowerBound != null) {
				JavaType newLowerBound = replaceTypeArgument(lowerBound, fix);
				return newLowerBound instanceof Wildcard ? JavaTypes.WILDCARD : JavaTypes.wildcardSuper(newLowerBound);
			}
			return createUpperBoundedWildcard(GenericTypes.toValueType(replaceTypeArgument(((Wildcard) t).getUpperBound(), fix)));
		}
		if (t.getComponentType() != null) {
			return JavaTypes.arrayOf(GenericTypes.toValueType(replaceTypeArgument(t.getComponentType(), fix)));
		}
		return replaceTypeArguments(t, typeArgument -> replaceTypeArgument(typeArgument, fix));
	}

	private static JavaType replaceTypeArguments(JavaType type, UnaryOperator<JavaType> replacement) {
		List<JavaType> typeArguments = new ArrayList<>();
		for (JavaType typeArgument : type.getTypeArguments()) {
			typeArguments.add(replacement.apply(typeArgument));
		}
		return new ClassType(type.toClass(), typeArguments, null, GenericTypes.getOuterBindings(type));
	}

	/**
	 * The solutions found while one type variable is solved. The variables of nested calls depend on each other in several
	 * ways, so the effort would grow exponentially with the depth without it. No conditions are added meanwhile.
	 */
	private static final class Solutions
	{
		final Map<OpenType, Optional<JavaType>>	solutions	= new IdentityHashMap<>();
		int										depth;
		int										numSolvedVariables;
		/**
		 * The lowest {@link OpenType#solvingDepth} of the variables that had no solution because they depend on themselves
		 */
		int										lowestCycle	= Integer.MAX_VALUE;
	}

	private static final ThreadLocal<Solutions>	SOLUTIONS	= new ThreadLocal<>();

	/**
	 * Returns the type argument that meets the conditions, or {@code null} if it is unknown
	 */
	@Nullable
	private static JavaType solve(OpenType openType, boolean fix) {
		if (openType.solution != null) {
			return openType.solution;
		}
		Solutions solutions = SOLUTIONS.get();
		if (openType.isBeingSolved) {
			if (solutions != null) {
				solutions.lowestCycle = Math.min(solutions.lowestCycle, openType.solvingDepth);
			}
			return null;
		}
		if (solutions != null) {
			Optional<JavaType> knownSolution = solutions.solutions.get(openType);
			return knownSolution != null ? knownSolution.orElse(null) : solve(openType, fix, solutions);
		}
		solutions = new Solutions();
		SOLUTIONS.set(solutions);
		try {
			return solve(openType, fix, solutions);
		} finally {
			SOLUTIONS.remove();
		}
	}

	@Nullable
	private static JavaType solve(OpenType openType, boolean fix, Solutions solutions) {
		if (++solutions.numSolvedVariables > MAX_NUM_SOLVED_VARIABLES) {
			return null;
		}
		int depth = ++solutions.depth;
		int outerLowestCycle = solutions.lowestCycle;
		solutions.lowestCycle = Integer.MAX_VALUE;
		openType.isBeingSolved = true;
		openType.solvingDepth = depth;
		JavaType solution;
		try {
			solution = findSolution(openType, fix);
			if (solution != null && !fitsUpperBounds(solution, openType)) {
				solution = null;
			}
		} finally {
			openType.isBeingSolved = false;
			solutions.depth--;
		}
		if (solutions.lowestCycle >= depth) {
			// independent of the variables that are still being solved
			solutions.solutions.put(openType, Optional.ofNullable(solution));
			solutions.lowestCycle = outerLowestCycle;
		} else {
			solutions.lowestCycle = Math.min(solutions.lowestCycle, outerLowestCycle);
		}
		if (fix && solution != null) {
			openType.solution = solution;
		}
		return solution;
	}

	@Nullable
	private static JavaType findSolution(OpenType openType, boolean fix) {
		List<JavaType> exactTypes = replaceKnownTypes(openType.exactTypes, fix);
		if (!exactTypes.isEmpty()) {
			JavaType result = exactTypes.get(0);
			for (JavaType exactType : exactTypes) {
				if (exactType.toClass() != result.toClass()) {
					return null;
				}
				result = mergeTypeArguments(result, exactType);
			}
			return result;
		}
		List<JavaType> lowerBounds = replaceKnownTypes(openType.lowerBounds, fix);
		if (!lowerBounds.isEmpty()) {
			return getCommonSuperType(lowerBounds);
		}
		// the declared bound is no information about the call
		List<JavaType> upperBounds = new ArrayList<>(openType.upperBounds);
		upperBounds.removeIf(upperBound -> upperBound == openType.declaredBound);
		return getMostSpecificType(replaceKnownTypes(upperBounds, fix));
	}

	@Nullable
	private static JavaType getMostSpecificType(List<JavaType> types) {
		JavaType result = null;
		for (JavaType type : types) {
			if (result == null || result.toClass().isAssignableFrom(type.toClass())) {
				result = type;
			}
		}
		return result;
	}

	/**
	 * Replaces the type variables in the conditions. Conditions that are unknown themselves are left out.
	 */
	private static List<JavaType> replaceKnownTypes(List<JavaType> types, boolean fix) {
		List<JavaType> result = new ArrayList<>();
		for (JavaType type : types) {
			JavaType t = dereference(type);
			JavaType knownType = t instanceof OpenType ? solve((OpenType) t, fix) : replaceTypeArgument(t, fix);
			if (knownType != null) {
				result.add(knownType);
			}
		}
		return result;
	}

	private static boolean fitsUpperBounds(JavaType solution, OpenType openType) {
		for (JavaType upperBound : openType.upperBounds) {
			JavaType bound = dereference(upperBound);
			if (!(bound instanceof OpenType) && !bound.toClass().isAssignableFrom(solution.toClass())) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Merges two types with the same class. Type arguments that differ are unknown.
	 */
	private static JavaType mergeTypeArguments(JavaType type1, JavaType type2) {
		if (type1.equals(type2) || type1 instanceof Wildcard || type2 instanceof Wildcard) {
			return type1;
		}
		List<JavaType> typeArguments1 = type1.getTypeArguments();
		List<JavaType> typeArguments2 = type2.getTypeArguments();
		if (typeArguments1.isEmpty() || typeArguments2.isEmpty()) {
			return typeArguments1.isEmpty() ? type2 : type1;
		}
		List<JavaType> typeArguments = new ArrayList<>();
		for (int i = 0; i < typeArguments1.size(); i++) {
			JavaType typeArgument1 = typeArguments1.get(i);
			JavaType typeArgument2 = typeArguments2.get(i);
			typeArguments.add(isUnknown(typeArgument1) || typeArgument1.equals(typeArgument2) ? typeArgument2
				: isUnknown(typeArgument2) ? typeArgument1 : JavaTypes.WILDCARD);
		}
		return new ClassType(type1.toClass(), typeArguments, null, GenericTypes.getOuterBindings(type1));
	}

	/*
	 * Common super types
	 */

	/**
	 * Returns the type that all types have in common: the common superclass or, if that is only {@code Object}, the common
	 * interface if there is exactly one. Otherwise, it is unknown ({@code null}). Type arguments that differ are unknown.
	 */
	@Nullable
	static JavaType getCommonSuperType(List<JavaType> types) {
		JavaType result = null;
		for (JavaType type : types) {
			JavaType valueType = box(GenericTypes.toValueType(type));
			result = result == null ? valueType : getCommonSuperType(result, valueType);
			if (result == null) {
				return null;
			}
		}
		return result;
	}

	@Nullable
	private static JavaType getCommonSuperType(JavaType type1, JavaType type2) {
		if (type1.equals(type2)) {
			return type1;
		}
		Class<?> commonClass = getCommonSuperClass(type1.toClass(), type2.toClass());
		if (commonClass == null) {
			return null;
		}
		List<JavaType> typeArguments1 = GenericTypes.asSuper(type1, commonClass).getTypeArguments();
		List<JavaType> typeArguments2 = GenericTypes.asSuper(type2, commonClass).getTypeArguments();
		if (typeArguments1.isEmpty() || typeArguments2.isEmpty()) {
			return JavaTypes.of(commonClass);
		}
		List<JavaType> typeArguments = new ArrayList<>();
		for (int i = 0; i < typeArguments1.size(); i++) {
			typeArguments.add(typeArguments1.get(i).equals(typeArguments2.get(i)) ? typeArguments1.get(i) : JavaTypes.WILDCARD);
		}
		return new ClassType(commonClass, typeArguments, null, Collections.emptyMap());
	}

	@Nullable
	private static Class<?> getCommonSuperClass(Class<?> class1, Class<?> class2) {
		if (class1.isAssignableFrom(class2)) {
			return class1;
		}
		if (class2.isAssignableFrom(class1)) {
			return class2;
		}
		for (Class<?> superClass = class1.getSuperclass(); superClass != null && superClass != Object.class; superClass = superClass.getSuperclass()) {
			if (superClass.isAssignableFrom(class2)) {
				return superClass;
			}
		}
		Set<Class<?>> commonInterfaces = new LinkedHashSet<>();
		collectInterfaces(class1, commonInterfaces);
		commonInterfaces.removeIf(commonInterface -> !commonInterface.isAssignableFrom(class2));
		List<Class<?>> mostSpecificInterfaces = new ArrayList<>(commonInterfaces);
		mostSpecificInterfaces.removeIf(i -> commonInterfaces.stream().anyMatch(other -> other != i && i.isAssignableFrom(other)));
		return mostSpecificInterfaces.size() == 1 ? mostSpecificInterfaces.get(0) : null;
	}

	private static void collectInterfaces(@Nullable Class<?> clazz, Set<Class<?>> interfaces) {
		if (clazz == null) {
			return;
		}
		if (clazz.isInterface()) {
			interfaces.add(clazz);
		}
		for (Class<?> superInterface : clazz.getInterfaces()) {
			collectInterfaces(superInterface, interfaces);
		}
		collectInterfaces(clazz.getSuperclass(), interfaces);
	}

	/*
	 * Helpers
	 */
	private static JavaType dereference(JavaType type) {
		JavaType result = type;
		while (result instanceof OpenType && ((OpenType) result).solution != null) {
			result = ((OpenType) result).solution;
		}
		return result;
	}

	/**
	 * The type argument {@code ?} says nothing about a type
	 */
	private static boolean isUnknown(JavaType type) {
		return type.equals(JavaTypes.WILDCARD);
	}

	private static JavaType box(JavaType type) {
		return type.isPrimitive() ? JavaTypes.of(MethodType.methodType(type.toClass()).wrap().returnType()) : type;
	}

	/**
	 * The component type of an array if it has type arguments or is a type variable
	 */
	@Nullable
	private static JavaType getGenericComponentType(JavaType type) {
		return type instanceof ClassType ? ((ClassType) type).getGenericComponentType() : null;
	}
}
