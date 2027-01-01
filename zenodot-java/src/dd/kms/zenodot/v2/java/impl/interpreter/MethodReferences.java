package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.java.api.completion.CompletionRequest;
import dd.kms.zenodot.v2.java.api.eval.Expectation;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.common.ConstructorScannerBuilder;
import dd.kms.zenodot.v2.java.common.GeneralizedExecutable;
import dd.kms.zenodot.v2.java.impl.common.Conversions;
import dd.kms.zenodot.v2.java.impl.common.JavaExecutable;
import dd.kms.zenodot.v2.java.syntax.nodes.MethodReferenceNode;
import dd.kms.zenodot.v2.java.syntax.nodes.ThisNode;
import dd.kms.zenodot.v2.java.syntax.nodes.TypeNode;
import dd.kms.zenodot.v2.java.types.CallTypes;
import dd.kms.zenodot.v2.java.types.GenericTypes;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;
import dd.kms.zenodot.v2.java.types.TypeInference;

import java.lang.reflect.*;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Method references ({@code Type::method}, {@code expression::method}, {@code Type::new}, {@code Type[]::new}).
 * See the concept, section "Method references".<br>
 * <br>
 * Evaluation has two steps, so that a method reference can be an argument of an overloaded method like a lambda:
 * <ol>
 *     <li>{@link #prepare}: evaluates the left side once (a bound receiver is evaluated when the reference is
 *     created) and collects the candidate methods or constructors.</li>
 *     <li>{@link #create}: matches the candidates against the functional interface and creates the proxy.</li>
 * </ol>
 */
final class MethodReferences
{
	static Value evaluate(MethodReferenceNode node, Context ctx) {
		Target target = prepare(ctx, node, ctx.getExpectation());
		return create(ctx, target, ctx.getExpectation());
	}

	/**
	 * The evaluated left side of a method reference and the candidates
	 */
	static final class Target
	{
		/**
		 * {@code null} for a target created to rate code completions
		 */
		@Nullable
		final MethodReferenceNode	node;
		final String				name;
		final boolean				constructorReference;
		final Value					qualifier;

		/**
		 * The type, or the class of the receiver (its runtime class if runtime types are used)
		 */
		final Class<?>				clazz;
		final boolean				bound;

		/**
		 * Methods or constructors with the referenced name; empty for array constructors
		 */
		final List<GeneralizedExecutable>	executables;

		/**
		 * The explicit type arguments of the referenced method
		 */
		final List<JavaType>		typeArguments;

		Target(@Nullable MethodReferenceNode node, String name, boolean constructorReference, Value qualifier, Class<?> clazz, boolean bound, List<GeneralizedExecutable> executables, List<JavaType> typeArguments) {
			this.node = node;
			this.name = name;
			this.constructorReference = constructorReference;
			this.qualifier = qualifier;
			this.clazz = clazz;
			this.bound = bound;
			this.executables = executables;
			this.typeArguments = typeArguments;
		}

		boolean isArrayConstructor() {
			return constructorReference && clazz.isArray();
		}

		String describe() {
			return JavaTypes.of(clazz).getName() + "::" + name;
		}
	}

	/**
	 * A target with a single method, used to rate code completions
	 */
	static Target forCompletion(Value qualifier, Class<?> clazz, boolean bound, Method method) {
		return new Target(null, method.getName(), false, qualifier, clazz, bound, Collections.singletonList(JavaExecutable.of(method)), Collections.emptyList());
	}

	/**
	 * A method or constructor that matches a functional method
	 */
	static final class Match
	{
		/**
		 * {@code null} for an array constructor
		 */
		@Nullable
		final GeneralizedExecutable	executable;

		/**
		 * True if the first parameter of the functional method is the receiver ({@code String::length})
		 */
		final boolean				unbound;

		Match(@Nullable GeneralizedExecutable executable, boolean unbound) {
			this.executable = executable;
			this.unbound = unbound;
		}

		Class<?> getReturnType(Target target) {
			return executable == null ? target.clazz : executable.getReturnType();
		}

		@Override
		public boolean equals(Object o) {
			if (this == o) return true;
			if (o == null || getClass() != o.getClass()) return false;
			Match match = (Match) o;
			return unbound == match.unbound && Objects.equals(executable, match.executable);
		}

		@Override
		public int hashCode() {
			return Objects.hash(executable, unbound);
		}

		@Override
		public String toString() {
			return executable == null ? "array constructor" : executable.toString();
		}
	}

	/*
	 * Step 1: left side and candidates
	 */
	static Target prepare(Context ctx, MethodReferenceNode node, Expectation expectation) {
		Node targetNode = node.getTarget();
		NameNode name = node.getName();
		Value qualifier = targetNode instanceof TypeNode
			? Value.ofType(Types.resolve(ctx, (TypeNode) targetNode))
			: ctx.evaluate(targetNode);
		switch (qualifier.getKind()) {
			case PACKAGE:
				throw ctx.error(targetNode, "Expected a type or an expression, but found package '" + qualifier.getPackageName() + "'");
			case VOID:
				throw ctx.error(targetNode, "Cannot reference methods of an expression of type void");
			default:
				break;
		}
		List<JavaType> typeArguments = Types.resolveTypeArguments(ctx, node.getTypeArguments());
		ctx.completeIfTarget(name, qualifier, expectation, CompletionRequest.NameContext.METHOD_REFERENCE);
		if (name.isEmpty()) {
			throw new Signals.SyntaxErrorReached(name);
		}
		String methodName = name.getName();
		boolean bound = qualifier.getKind() == Value.Kind.OBJECT;
		Class<?> clazz = Members.getTargetClass(ctx, qualifier);
		if (clazz == null) {
			throw Members.nullTypeTarget(ctx, name, "method '" + methodName + "'");
		}
		if (bound && qualifier.getObjectOrIndeterminate() == null && ctx.isExecution()) {
			// like in Java, the receiver of a bound method reference is checked when the reference is created
			throw Members.nullTarget(name, "method '" + methodName + "'");
		}
		ctx.checkIsInstanceOfDeclaredType(targetNode, qualifier);
		if (node.isConstructorReference()) {
			if (bound) {
				throw ctx.error(name, "A constructor reference requires a type, not an expression");
			}
			List<GeneralizedExecutable> constructors = getConstructors(ctx, name, clazz);
			Executables.retainForTypeArguments(ctx, name, constructors, typeArguments);
			return new Target(node, methodName, true, qualifier, clazz, false, constructors, typeArguments);
		}
		if (clazz.isPrimitive()) {
			throw ctx.error(name, "Cannot reference methods of primitive type '" + clazz.getName() + "'");
		}
		List<GeneralizedExecutable> methods = Members.getMethods(ctx, clazz, methodName, false, true).stream()
			.map(JavaExecutable::of)
			.filter(method -> !bound || method.isInstanceMethod())
			.collect(Collectors.toList());
		if (methods.isEmpty()) {
			if (ctx.isLenient() && qualifier.isIndeterminate()) {
				throw ctx.unresolvableUntilRuntime();
			}
			boolean exists = !Members.getMethods(ctx, clazz, methodName, false, false).isEmpty();
			if (!exists && targetNode instanceof ThisNode && ctx.run.scriptMethods.isDeclared(methodName)) {
				throw ctx.error(name, "'this' has no method '" + methodName + "'. Use a lambda to refer to the method of the script, e.g. x -> " + methodName + "(x).");
			}
			throw ctx.error(name, exists ? "Method '" + methodName + "' is not visible" : "Unknown method '" + methodName + "' in '" + JavaTypes.of(clazz).getName() + "'");
		}
		Executables.retainForTypeArguments(ctx, name, methods, typeArguments);
		return new Target(node, methodName, false, qualifier, clazz, bound, methods, typeArguments);
	}

	private static List<GeneralizedExecutable> getConstructors(Context ctx, NameNode name, Class<?> clazz) {
		if (clazz.isArray()) {
			return Collections.emptyList();
		}
		String className = JavaTypes.of(clazz).getName();
		if (clazz.isPrimitive()) {
			throw ctx.error(name, "Cannot instantiate '" + className + "' with 'new'");
		}
		if (clazz.isInterface() || Modifier.isAbstract(clazz.getModifiers())) {
			throw ctx.error(name, "Cannot instantiate abstract class or interface '" + className + "'");
		}
		if (clazz.getEnclosingClass() != null && !Modifier.isStatic(clazz.getModifiers())) {
			throw ctx.error(name, "Cannot instantiate non-static inner class '" + className + "'");
		}
		List<GeneralizedExecutable> constructors = JavaExecutable.ofAll(ConstructorScannerBuilder.create()
			.minimumAccessModifier(ctx.getSettings().getMinimumMethodAccessModifier())
			.build()
			.getConstructors(clazz));
		if (constructors.isEmpty()) {
			throw ctx.error(name, "Class '" + className + "' has no visible constructor");
		}
		return constructors;
	}

	/*
	 * Step 2: matching and creation
	 */
	static Value create(Context ctx, Target target, Expectation expectation) {
		MethodReferenceNode node = Objects.requireNonNull(target.node);
		List<JavaType> functionalInterfaces = getFunctionalInterfaces(expectation);
		if (functionalInterfaces.isEmpty()) {
			throw ctx.error(node, "A method reference requires a functional interface as target type");
		}
		functionalInterfaces.forEach(MethodReferences::closeParameterTypes);
		JavaType functionalInterface = null;
		Method functionalMethod = null;
		Class<?>[] parameterTypes = null;
		List<Match> matches = Collections.emptyList();
		for (JavaType candidate : functionalInterfaces) {
			Method method = Lambdas.getFunctionalMethod(candidate.toClass());
			Class<?>[] types = getParameterTypes(candidate, method, expectation);
			matches = findMatches(target, types, getReturnType(candidate, method));
			if (!matches.isEmpty()) {
				functionalInterface = candidate;
				functionalMethod = method;
				parameterTypes = types;
				break;
			}
		}
		NameNode name = node.getName();
		if (functionalInterface == null) {
			JavaType firstInterface = functionalInterfaces.get(0);
			String what = node.isConstructorReference() ? "No constructor of '" + JavaTypes.of(target.clazz).getName() + "'" : "No method '" + name.getName() + "' of '" + JavaTypes.of(target.clazz).getName() + "'";
			throw ctx.typeError(name, what + " matches the method '" + JavaExecutable.of(Lambdas.getFunctionalMethod(firstInterface.toClass())) + "' of '" + firstInterface.getName() + "'", target.qualifier);
		}
		boolean selectAtRuntime = ctx.getSettings().getEvaluationMode() == EvaluationMode.DYNAMIC_TYPING;
		Match selected = matches.size() == 1 ? matches.get(0) : null;
		if (selected == null && !selectAtRuntime) {
			throw ctx.typeError(name, "Ambiguous method reference. Possible candidates are: " + matches.stream().map(Match::toString).collect(Collectors.joining(", ")), target.qualifier);
		}
		for (Match match : matches) {
			if (match.executable != null) {
				ctx.recordConstruct(name, node, match.executable.getWrappedExecutable(), AccessKind.CALL, target.clazz);
			}
		}
		Class<?> returnType = functionalMethod.getReturnType();
		ctx.run.lambdaResultTypes.put(node, returnType == void.class ? void.class : selected != null ? selected.getReturnType(target) : returnType);
		if (selected != null && TypeInference.isOpen(functionalInterface)) {
			addConditions(ctx, target, selected, functionalInterface, functionalMethod);
		}
		if (!ctx.isExecution()) {
			return Value.indeterminate(functionalInterface);
		}
		Object receiver = target.bound ? target.qualifier.getObject() : null;
		Context captureCtx = ctx;
		JavaType finalFunctionalInterface = TypeInference.getType(functionalInterface);
		Class<?>[] finalParameterTypes = parameterTypes;
		String description = "Method reference (" + functionalInterface.getName() + ": " + target.describe() + ")";
		Object proxy = Lambdas.createProxy(functionalInterface.toClass(), functionalMethod, description, arguments -> {
			return Lambdas.invoke(captureCtx, callCtx -> {
				Match match = selected != null ? selected : selectForArguments(callCtx, target, finalFunctionalInterface, finalParameterTypes, returnType, arguments);
				return invoke(callCtx, target, match, receiver, finalParameterTypes, returnType, arguments);
			});
		});
		return Value.of(proxy, functionalInterface);
	}

	private static void closeParameterTypes(JavaType functionalInterface) {
		GenericTypes.getFunctionParameterTypes(functionalInterface, Lambdas.getFunctionalMethod(functionalInterface.toClass())).forEach(TypeInference::closeIfKnown);
	}

	/**
	 * If the name refers to a single method, then its class and its parameters can determine type variables of the call the
	 * reference is passed to: {@code T} is a {@code Channel} in {@code comparing(Channel::getName)}. Java calls such a
	 * method reference exact (JLS 15.13.1).
	 */
	static void addParameterConditions(Target target, JavaType functionalInterface) {
		Method method = Lambdas.getFunctionalMethod(functionalInterface.toClass());
		if (method == null || target.executables.size() != 1 || target.constructorReference) {
			return;
		}
		GeneralizedExecutable executable = target.executables.get(0);
		List<JavaType> parameterTypes = GenericTypes.getFunctionParameterTypes(functionalInterface, method);
		boolean unbound = executable.isInstanceMethod() && !target.bound;
		if (executable.isVarArgs() || parameterTypes.size() != executable.getParameterTypes().length + (unbound ? 1 : 0)) {
			return;
		}
		JavaType targetType = target.qualifier.getDeclaredType();
		if (unbound && (target.clazz.getTypeParameters().length == 0 || !targetType.getTypeArguments().isEmpty())) {
			TypeInference.addAssignment(parameterTypes.get(0), targetType);
		}
		if (!unbound && (!target.typeArguments.isEmpty() || !Executables.isGeneric(executable.getWrappedExecutable(), null))) {
			addAssignments(parameterTypes, executable, Executables.getCallTypes(executable, targetType, target.typeArguments));
		}
	}

	/**
	 * Adds the conditions for the parameters and the result of the selected method
	 */
	private static void addConditions(Context ctx, Target target, Match match, JavaType functionalInterface, Method functionalMethod) {
		JavaType returnType = GenericTypes.getFunctionReturnType(functionalInterface, functionalMethod);
		JavaType targetType = target.bound ? ctx.getEffectiveType(target.qualifier) : target.qualifier.getDeclaredType();
		if (match.executable == null) {
			TypeInference.addAssignment(targetType, returnType);
			return;
		}
		List<JavaType> parameterTypes = GenericTypes.getFunctionParameterTypes(functionalInterface, functionalMethod);
		if (match.unbound) {
			JavaType receiverType = parameterTypes.remove(0);
			if (target.clazz.isAssignableFrom(receiverType.toClass())) {
				// the type arguments of "Map.Entry" in "Map.Entry::getKey" are those of the parameter
				targetType = receiverType;
			}
		}
		if (targetType.getTypeArguments().isEmpty()) {
			targetType = target.constructorReference ? TypeInference.openTypeArguments(target.clazz) : JavaTypes.withUnknownArguments(targetType.toClass());
		}
		CallTypes types = Executables.getCallTypes(match.executable, targetType, target.typeArguments);
		addAssignments(parameterTypes, match.executable, types);
		if (returnType.toClass() != void.class) {
			TypeInference.addAssignment(types.getReturnType(), returnType);
		}
	}

	private static void addAssignments(List<JavaType> argumentTypes, GeneralizedExecutable executable, CallTypes types) {
		for (int i = 0; i < argumentTypes.size(); i++) {
			TypeInference.addAssignment(argumentTypes.get(i), Executables.getParameterType(executable, i, types, argumentTypes.get(i)));
		}
	}

	private static List<JavaType> getFunctionalInterfaces(Expectation expectation) {
		List<JavaType> expectedTypes = expectation.getExpectedTypes();
		if (expectedTypes == null || expectation.getKind() == Expectation.Kind.HINT) {
			// a hint is no target type, e.g. for the operand of a unary operator
			return Collections.emptyList();
		}
		return expectedTypes.stream()
			.filter(type -> Lambdas.getFunctionalMethod(type.toClass()) != null)
			.collect(Collectors.toList());
	}

	private static Class<?>[] getParameterTypes(JavaType functionalInterface, Method functionalMethod, Expectation expectation) {
		Class<?>[] overriddenParameterTypes = expectation.getLambdaParameterTypes();
		boolean isOverridden = overriddenParameterTypes != null && overriddenParameterTypes.length == functionalMethod.getParameterCount();
		return Lambdas.getParameterTypes(functionalInterface, functionalMethod, isOverridden ? expectation : Expectation.NONE).stream()
			.map(JavaType::toClass)
			.toArray(Class<?>[]::new);
	}

	private static Class<?> getReturnType(JavaType functionalInterface, Method functionalMethod) {
		JavaType returnType = GenericTypes.getFunctionReturnType(functionalInterface, functionalMethod);
		// the reference can determine an open type variable, so that is no restriction
		return TypeInference.isOpenVariable(returnType) ? functionalMethod.getReturnType() : returnType.toClass();
	}

	/**
	 * Returns whether the method reference matches one of the functional interfaces among {@code types}. Used
	 * to filter the overloads of a method the reference is passed to.
	 */
	static boolean isAcceptedByAny(Target target, Collection<JavaType> types) {
		return getAcceptingType(target, types) != null;
	}

	@Nullable
	static JavaType getAcceptingType(Target target, Collection<JavaType> types) {
		for (JavaType type : types) {
			Method method = Lambdas.getFunctionalMethod(type.toClass());
			if (method != null && !findMatches(target, getParameterTypes(type, method, Expectation.NONE), getReturnType(type, method)).isEmpty()) {
				return type;
			}
		}
		return null;
	}

	/**
	 * Returns whether the method reference matches the functional method of {@code type} with a method that
	 * returns a value
	 */
	static boolean matchesWithValue(Target target, JavaType type) {
		Method method = Lambdas.getFunctionalMethod(type.toClass());
		if (method == null) {
			return false;
		}
		return findMatches(target, getParameterTypes(type, method, Expectation.NONE), getReturnType(type, method)).stream()
			.anyMatch(match -> match.getReturnType(target) != void.class);
	}

	/**
	 * Returns whether the method reference matches a functional interface the expectation contains. Used to
	 * rate code completions.
	 */
	static boolean matchesExpectation(Target target, Expectation expectation) {
		for (JavaType functionalInterface : getFunctionalInterfaces(expectation)) {
			Method method = Lambdas.getFunctionalMethod(functionalInterface.toClass());
			if (!findMatches(target, getParameterTypes(functionalInterface, method, expectation), getReturnType(functionalInterface, method)).isEmpty()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Matches the candidates strictly, and if none matches, leniently: then a parameter of the functional
	 * method that can be cast to the parameter of the candidate is accepted, too. If type arguments are unknown,
	 * {@code String::length} as {@code Function} receives an {@code Object}.
	 */
	static List<Match> findMatches(Target target, Class<?>[] parameterTypes, Class<?> returnType) {
		List<Match> strictMatches = findMatches(target, parameterTypes, returnType, false);
		return strictMatches.isEmpty() ? findMatches(target, parameterTypes, returnType, true) : strictMatches;
	}

	private static List<Match> findMatches(Target target, Class<?>[] parameterTypes, Class<?> returnType, boolean lenient) {
		if (target.isArrayConstructor()) {
			boolean matches = parameterTypes.length == 1
				&& accepts(parameterTypes[0], int.class, lenient)
				&& isReturnTypeCompatible(target.clazz, returnType, lenient);
			return matches ? Collections.singletonList(new Match(null, false)) : Collections.emptyList();
		}
		Class<?>[] parametersWithoutReceiver = parameterTypes.length == 0 ? null : Arrays.copyOfRange(parameterTypes, 1, parameterTypes.length);
		boolean receiverMatches = parameterTypes.length > 0 && !parameterTypes[0].isPrimitive() && accepts(parameterTypes[0], target.clazz, lenient);
		List<GeneralizedExecutable> withoutReceiver = new ArrayList<>();
		List<GeneralizedExecutable> withReceiver = new ArrayList<>();
		for (GeneralizedExecutable executable : target.executables) {
			if (!isReturnTypeCompatible(executable.getReturnType(), returnType, lenient)) {
				continue;
			}
			if (executable.isInstanceMethod() && !target.bound) {
				if (receiverMatches && isApplicable(executable, parametersWithoutReceiver, lenient)) {
					withReceiver.add(executable);
				}
			} else if (isApplicable(executable, parameterTypes, lenient)) {
				withoutReceiver.add(executable);
			}
		}
		List<Match> matches = new ArrayList<>();
		for (GeneralizedExecutable executable : selectMostSpecific(withoutReceiver, parameterTypes, lenient)) {
			matches.add(new Match(executable, false));
		}
		for (GeneralizedExecutable executable : selectMostSpecific(withReceiver, parametersWithoutReceiver, lenient)) {
			matches.add(new Match(executable, true));
		}
		return matches;
	}

	private static boolean isApplicable(GeneralizedExecutable executable, Class<?>[] argumentTypes, boolean lenient) {
		if (!Executables.acceptsNumberOfArguments(executable, argumentTypes.length)) {
			return false;
		}
		for (int i = 0; i < argumentTypes.length; i++) {
			Class<?> argumentType = argumentTypes[i];
			if (Executables.getExpectedArgumentTypes(executable, i).stream().noneMatch(expectedType -> accepts(argumentType, expectedType, lenient))) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Selects the most specific executables like for a call. Lenient matches are not ranked: two of them are
	 * ambiguous.
	 */
	private static List<GeneralizedExecutable> selectMostSpecific(List<GeneralizedExecutable> executables, Class<?>[] argumentTypes, boolean lenient) {
		if (lenient || executables.size() <= 1) {
			return executables;
		}
		List<GeneralizedExecutable> bestMatches = Executables.getBestMatchingExecutables(executables, argumentTypes);
		return bestMatches.isEmpty() ? executables : bestMatches;
	}

	private static boolean accepts(Class<?> source, Class<?> target, boolean lenient) {
		return Conversions.isConvertible(source, target) || lenient && Conversions.isCastable(source, target);
	}

	private static boolean isReturnTypeCompatible(Class<?> referencedReturnType, Class<?> functionalReturnType, boolean lenient) {
		if (functionalReturnType == void.class) {
			return true;
		}
		return referencedReturnType != void.class && accepts(referencedReturnType, functionalReturnType, lenient);
	}

	/*
	 * Invocation
	 */

	/**
	 * Dynamic typing: selects the method by the runtime classes of the arguments, cached per runtime classes
	 */
	private static Match selectForArguments(Context ctx, Target target, JavaType functionalInterface, Class<?>[] parameterTypes, Class<?> returnType, Object[] arguments) {
		Class<?>[] argumentClasses = new Class<?>[parameterTypes.length];
		for (int i = 0; i < parameterTypes.length; i++) {
			Object argument = arguments[i];
			argumentClasses[i] = argument == null || parameterTypes[i].isPrimitive() ? parameterTypes[i] : argument.getClass();
		}
		List<Object> cacheKey = Arrays.asList(functionalInterface, target.clazz, Arrays.asList(argumentClasses));
		List<Match> matches = ctx.run.cache.get(Objects.requireNonNull(target.node), cacheKey, () -> findMatches(target, argumentClasses, returnType));
		if (matches.size() != 1) {
			String message = matches.isEmpty()
				? "No method of " + target.describe() + " matches the arguments " + Arrays.toString(argumentClasses)
				: "Ambiguous method reference " + target.describe() + " for the arguments " + Arrays.toString(argumentClasses) + ". Possible candidates are: " + matches.stream().map(Match::toString).collect(Collectors.joining(", "));
			// like a member that is missing at runtime under dynamic typing, this is a semantic error
			throw ctx.error(Objects.requireNonNull(target.node).getName(), message);
		}
		return matches.get(0);
	}

	@Nullable
	private static Object invoke(Context ctx, Target target, Match match, @Nullable Object receiver, Class<?>[] parameterTypes, Class<?> returnType, Object[] arguments) throws Throwable {
		Object result;
		if (match.executable == null) {
			int length = (Integer) Conversions.convert(arguments[0], int.class);
			result = Array.newInstance(target.clazz.getComponentType(), length);
		} else {
			GeneralizedExecutable executable = match.executable;
			Object instance;
			List<Object> argumentList = new ArrayList<>(Arrays.asList(arguments));
			List<Class<?>> argumentTypes = new ArrayList<>(Arrays.asList(parameterTypes));
			if (match.unbound) {
				instance = argumentList.remove(0);
				argumentTypes.remove(0);
				if (instance == null) {
					throw new NullPointerException("Cannot invoke " + executable + " on null");
				}
				instance = Conversions.convert(instance, target.clazz);
			} else {
				instance = executable.isInstanceMethod() ? receiver : null;
			}
			Object[] argumentArray = Executables.createArgumentArray(executable, argumentList, argumentTypes);
			NameNode name = Objects.requireNonNull(target.node).getName();
			result = Executables.call(ctx, target.node, name, executable, instance, argumentArray);
		}
		return returnType == void.class ? null : Conversions.convert(result, returnType);
	}

	private MethodReferences() {}
}
