package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.eval.ExecutionAbortedError;
import dd.kms.zenodot.v2.core.nodes.ErrorNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.java.api.completion.CallerContext;
import dd.kms.zenodot.v2.java.api.eval.Expectation;
import dd.kms.zenodot.v2.java.api.eval.NodeException;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.common.*;
import dd.kms.zenodot.v2.java.impl.common.Conversions;
import dd.kms.zenodot.v2.java.impl.common.JavaExecutable;
import dd.kms.zenodot.v2.java.impl.result.ExecutableArgumentInfoImpl;
import dd.kms.zenodot.v2.java.syntax.nodes.LambdaNode;
import dd.kms.zenodot.v2.java.syntax.nodes.MethodReferenceNode;
import dd.kms.zenodot.v2.java.types.CallTypes;
import dd.kms.zenodot.v2.java.types.GenericTypes;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;
import dd.kms.zenodot.v2.java.types.TypeInference;

import java.lang.reflect.*;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Lookup and access of fields, methods and constructors
 */
final class Members
{
	private static final Method	ARRAY_CLONE	= getArrayClone();

	private static Method getArrayClone() {
		try {
			return Object.class.getDeclaredMethod("clone");
		} catch (NoSuchMethodException e) {
			throw new IllegalStateException(e);
		}
	}

	/*
	 * Fields
	 */
	static List<GeneralizedField> getFields(Context ctx, Class<?> clazz, @Nullable String name, boolean staticOnly, boolean considerMinimumAccessModifier) {
		FieldScannerBuilder builder = FieldScannerBuilder.create()
			.staticMode(staticOnly ? StaticMode.STATIC : StaticMode.BOTH)
			.minimumAccessModifier(considerMinimumAccessModifier ? ctx.getSettings().getMinimumFieldAccessModifier() : AccessModifier.PRIVATE);
		if (name != null) {
			builder.name(name);
		}
		return builder.build().getFields(clazz);
	}

	/**
	 * Returns the field {@code name} of the target (an object or a type) or {@code null} if there is none
	 */
	@Nullable
	static GeneralizedField findField(Context ctx, Value target, String name) {
		Class<?> clazz = getTargetClass(ctx, target);
		if (clazz == null) {
			return null;
		}
		List<GeneralizedField> fields = getFields(ctx, clazz, name, target.getKind() == Value.Kind.TYPE, true);
		return fields.isEmpty() ? null : fields.get(0);
	}

	/**
	 * @param node	the whole access, e.g. {@code a.b} for the name {@code b}
	 */
	static Value accessField(Context ctx, Node node, NameNode nameNode, Value target) {
		String name = nameNode.getName();
		GeneralizedField field = findField(ctx, target, name);
		if (field == null) {
			throw fieldNotFound(ctx, nameNode, target, name);
		}
		if (!ctx.isAssignmentTarget()) {
			recordField(ctx, node, nameNode, field, AccessKind.READ, getTargetClass(ctx, target));
		}
		return readField(ctx, node, nameNode, field, target);
	}

	private static RuntimeException fieldNotFound(Context ctx, NameNode nameNode, Value target, String name) {
		Class<?> clazz = getTargetClass(ctx, target);
		if (clazz == null) {
			return nullTypeTarget(ctx, nameNode, "field '" + name + "'");
		}
		if (ctx.isLenient() && target.isIndeterminate()) {
			return ctx.unresolvableUntilRuntime();
		}
		// distinguish between "unknown field" and "field not visible"
		boolean exists = !getFields(ctx, clazz, name, target.getKind() == Value.Kind.TYPE, false).isEmpty();
		return ctx.error(nameNode, exists ? "Field '" + name + "' is not visible" : "Unknown field '" + name + "'");
	}

	/**
	 * The {@code length} of an array is no field for reflection, and it reveals nothing worth protecting, so it is not
	 * reported
	 */
	private static void recordField(Context ctx, Node node, Node nameNode, GeneralizedField field, AccessKind kind, @Nullable Class<?> targetClass) {
		if (field.getWrappedField() != null) {
			ctx.recordConstruct(nameNode, node, field.getWrappedField(), kind, targetClass);
		}
	}

	private static void beforeFieldAccess(Context ctx, Node node, Node nameNode, GeneralizedField field, AccessKind kind, @Nullable Object instance, Object... writtenValue) {
		if (field.getWrappedField() != null) {
			ctx.beforeAccess(nameNode, node, field.getWrappedField(), kind, instance, writtenValue);
		}
	}

	/**
	 * Returns the type of a field of {@code targetType} with its type arguments
	 */
	static JavaType getFieldType(GeneralizedField field, JavaType targetType) {
		return Modifier.isStatic(field.getModifiers())
			? JavaTypes.of(field.getGenericType())
			: GenericTypes.getMemberType(targetType, field.getDeclaringClass(), field.getGenericType());
	}

	static Value readField(Context ctx, Node node, Node nameNode, GeneralizedField field, Value target) {
		boolean isStatic = Modifier.isStatic(field.getModifiers());
		JavaType targetType = getTargetType(ctx, target);
		// determining a type with type arguments takes longer than the access itself
		JavaType fieldType = ctx.run.cache.get(nameNode, Arrays.asList("field type", field.getDeclaringClass(), field.getName(), targetType), () -> getFieldType(field, targetType));
		if (!isStatic) {
			ctx.checkIsInstanceOfDeclaredType(nameNode, target);
		}
		Object targetObject = isStatic ? null : target.getObjectOrIndeterminate();
		Value.Setter setter = Modifier.isFinal(field.getModifiers()) ? null : createFieldSetter(ctx, node, nameNode, field, getTargetClass(ctx, target), targetObject);
		if (!ctx.isEvaluateValues() || targetObject == Value.INDETERMINATE || ctx.isWriteOnly()) {
			return Value.of(Value.INDETERMINATE, fieldType, setter);
		}
		if (isStatic && !ctx.isExecuteSideEffects()) {
			/*
			 * Reading a static field initializes its class, which runs the static initializer. Runs without side
			 * effects call no access listener, so they must not run code that no listener has seen. The class is
			 * initialized when an execution run reads the field, after the listeners have allowed it.
			 */
			return Value.of(Value.INDETERMINATE, fieldType, setter);
		}
		if (!isStatic && targetObject == null) {
			if (!ctx.isExecution()) {
				// it is up to the execution whether this access takes place at all
				return Value.of(Value.INDETERMINATE, fieldType, setter);
			}
			throw nullTarget(nameNode, "field '" + field.getName() + "'");
		}
		beforeFieldAccess(ctx, node, nameNode, field, AccessKind.READ, targetObject);
		try {
			ReflectionUtils.tryMakeAccessible(field);
			return Value.of(field.get(targetObject), fieldType, setter);
		} catch (IllegalAccessException e) {
			throw ctx.error(nameNode, "Cannot access field '" + field.getName() + "': " + e.getMessage(), e);
		} catch (Throwable t) {
			if (ctx.isExecution()) {
				throw new Signals.ScriptException(nameNode, t);
			}
			return Value.of(Value.INDETERMINATE, fieldType, setter);
		}
	}

	private static Value.Setter createFieldSetter(Context ctx, Node node, Node nameNode, GeneralizedField field, @Nullable Class<?> targetClass, @Nullable Object targetObject) {
		boolean executeSideEffects = ctx.isExecuteSideEffects();
		return value -> {
			recordField(ctx, node, nameNode, field, AccessKind.WRITE, targetClass);
			if (!executeSideEffects || value == Value.INDETERMINATE || targetObject == Value.INDETERMINATE) {
				return;
			}
			if (targetObject == null && !Modifier.isStatic(field.getModifiers())) {
				throw new NullPointerException("Cannot set field '" + field.getName() + "' of null");
			}
			beforeFieldAccess(ctx, node, nameNode, field, AccessKind.WRITE, targetObject, new Object[]{ value });
			ReflectionUtils.tryMakeAccessible(field);
			field.set(targetObject, Conversions.convert(value, field.getType()));
		};
	}

	/*
	 * Methods
	 */
	/**
	 * Returns the methods of a class or interface. An interface also has the public methods of {@code Object} (JLS 9.2).
	 */
	static List<Method> getMethods(Context ctx, Class<?> clazz, @Nullable String name, boolean staticOnly, boolean considerMinimumAccessModifier) {
		MethodScannerBuilder builder = MethodScannerBuilder.create()
			.staticMode(staticOnly ? StaticMode.STATIC : StaticMode.BOTH)
			.minimumAccessModifier(considerMinimumAccessModifier ? ctx.getSettings().getMinimumMethodAccessModifier() : AccessModifier.PRIVATE);
		if (name != null) {
			builder.name(name);
		}
		List<Method> methods = builder.build().getMethods(clazz);
		if (staticOnly || !clazz.isInterface()) {
			return methods;
		}
		List<Method> result = new ArrayList<>(methods);
		builder.build().getMethods(Object.class).stream()
			.filter(method -> Modifier.isPublic(method.getModifiers()))
			.filter(method -> methods.stream().noneMatch(m -> m.getName().equals(method.getName()) && Arrays.equals(m.getParameterTypes(), method.getParameterTypes())))
			.forEach(result::add);
		return result;
	}

	/**
	 * Returns the visible methods with a name like {@link #getMethods(Context, Class, String, boolean, boolean)}. Searching them
	 * takes longer than the rest of a call, so they are cached. An extension can call several methods for one node.
	 */
	private static List<Method> getMethods(Context ctx, Node callNode, Class<?> clazz, String name, boolean staticOnly) {
		return ctx.run.cache.get(callNode, Arrays.asList("methods", clazz, name, staticOnly), () -> getMethods(ctx, clazz, name, staticOnly, true));
	}

	/**
	 * Reports a method without parameters that Java calls on behalf of the script, e.g. {@code iterator()} in an enhanced {@code for}. A
	 * listener that denies the explicit call must also be able to deny this one.
	 *
	 * @param node		the expression with the object the method is called on
	 * @param clazz		the class in which a call in the script would look for the method
	 */
	static void recordImplicitCall(Context ctx, Node node, Class<?> clazz, String name) {
		if (ctx.run.collectConstructUses) {
			ctx.recordConstruct(node, node, getImplicitlyCalledMethod(ctx, node, clazz, name), AccessKind.CALL, clazz);
		}
	}

	/**
	 * Informs the access listeners about a call like {@link #recordImplicitCall}
	 */
	static void beforeImplicitCall(Context ctx, Node node, Class<?> clazz, String name, Object instance) {
		if (!ctx.run.config.getAccessListeners().isEmpty()) {
			ctx.beforeAccess(node, getImplicitlyCalledMethod(ctx, node, clazz, name), AccessKind.CALL, instance, new Object[0]);
		}
	}

	private static Method getImplicitlyCalledMethod(Context ctx, Node node, Class<?> clazz, String name) {
		return ctx.run.cache.get(node, Arrays.asList("implicitly called method", clazz, name), () -> getMethods(ctx, clazz, name, false, false).stream()
			.filter(method -> method.getParameterCount() == 0)
			.findFirst()
			.orElseThrow(() -> new IllegalStateException(clazz + " has no method '" + name + "'")));
	}

	/**
	 * Calls method {@code nameNode} on the target (an object or a type)
	 */
	static Value callMethod(Context ctx, Node callNode, NameNode nameNode, Value target, List<JavaType> typeArguments, List<Node> argumentNodes) {
		String name = nameNode.getName();
		Class<?> clazz = getTargetClass(ctx, target);
		if (clazz == null) {
			throw nullTypeTarget(ctx, nameNode, "method '" + name + "'");
		}
		boolean staticOnly = target.getKind() == Value.Kind.TYPE;
		if (clazz.isArray() && !staticOnly && name.equals(ARRAY_CLONE.getName()) && argumentNodes.isEmpty()) {
			return cloneArray(ctx, callNode, nameNode, target);
		}
		List<Method> methods = getMethods(ctx, callNode, clazz, name, staticOnly);
		if (methods.isEmpty()) {
			if (ctx.isLenient() && target.isIndeterminate()) {
				throw ctx.unresolvableUntilRuntime();
			}
			boolean exists = !getMethods(ctx, clazz, name, staticOnly, false).isEmpty();
			throw ctx.error(nameNode, exists ? "Method '" + name + "' is not visible" : "Unknown method '" + name + "'");
		}
		ctx.checkIsInstanceOfDeclaredType(nameNode, target);
		Object callerObject = staticOnly ? null : target.getObjectOrIndeterminate();
		return callMethod(ctx, callNode, nameNode, getTargetType(ctx, target), methods, callerObject, typeArguments, argumentNodes);
	}

	/**
	 * Arrays have a public method {@code clone()} that returns their own type (JLS 10.7), which reflection does not know
	 */
	private static Value cloneArray(Context ctx, Node callNode, NameNode nameNode, Value target) {
		ctx.recordConstruct(nameNode, callNode, ARRAY_CLONE, AccessKind.CALL, null);
		ctx.checkIsInstanceOfDeclaredType(nameNode, target);
		JavaType arrayType = getTargetType(ctx, target);
		if (!ctx.isExecuteSideEffects() || target.isIndeterminate()) {
			return Value.indeterminate(arrayType);
		}
		Object array = target.getObject();
		if (array == null) {
			throw nullTarget(nameNode, "method '" + nameNode.getName() + "'");
		}
		ctx.beforeAccess(nameNode, callNode, ARRAY_CLONE, AccessKind.CALL, array, new Object[0]);
		int length = Array.getLength(array);
		Object clone = Array.newInstance(array.getClass().getComponentType(), length);
		System.arraycopy(array, 0, clone, 0, length);
		return Value.of(clone, arrayType);
	}

	/**
	 * Selects one of the {@code methods} by the arguments and calls it
	 *
	 * @param targetType	the type the methods have been looked up in, or {@code null} if they come from
	 *						several classes (static imports)
	 * @param callerObject	the object for instance methods, or {@code null} for static methods
	 * @param typeArguments	see {@link Executables#getCallTypes}
	 */
	static Value callMethod(Context ctx, Node callNode, NameNode nameNode, @Nullable JavaType targetType, List<Method> methods, @Nullable Object callerObject, List<JavaType> typeArguments, List<Node> argumentNodes) {
		List<GeneralizedExecutable> executables = JavaExecutable.ofAll(methods);
		Executables.retainForTypeArguments(ctx, nameNode, executables, typeArguments);
		Arguments arguments = evaluateArguments(ctx, callNode, executables, targetType, typeArguments, argumentNodes, callerObject);
		GeneralizedExecutable selectedMethod = selectMethod(ctx, callNode, nameNode, arguments);
		ctx.recordConstruct(nameNode, callNode, selectedMethod.getWrappedExecutable(), AccessKind.CALL, targetType == null ? null : targetType.toClass(),
			() -> KnownValues.ofCall(ctx, callNode, selectedMethod, callerObject, argumentNodes, arguments.values));
		List<Value> argumentValues = arguments.completeLambdas(ctx, selectedMethod);

		JavaType returnType = arguments.getResultType(selectedMethod);
		boolean isVoid = returnType.toClass() == void.class;
		Object instance = selectedMethod.isInstanceMethod() ? callerObject : null;
		if (!ctx.isExecuteSideEffects() || instance == Value.INDETERMINATE || containsIndeterminate(argumentValues)) {
			return isVoid ? Value.VOID : Value.indeterminate(returnType);
		}
		if (selectedMethod.isInstanceMethod() && instance == null) {
			throw nullTarget(nameNode, "method '" + nameNode.getName() + "'");
		}
		Object result = invoke(ctx, callNode, nameNode, selectedMethod, instance, argumentValues);
		return isVoid ? Value.VOID : Value.of(result, returnType);
	}

	/**
	 * Calls a method declared in the script. This is no access to a construct, so it is not reported; the accesses in
	 * its body are.
	 */
	static Value callScriptMethod(Context ctx, Node callNode, NameNode nameNode, List<Node> argumentNodes) {
		List<ScriptMethod> methods = ctx.run.scriptMethods.getMethods(nameNode.getName());
		if (methods.isEmpty()) {
			// the error in the signature has been reported
			throw new Signals.SyntaxErrorReached(nameNode);
		}
		Arguments arguments = evaluateArguments(ctx, callNode, new ArrayList<>(methods), null, Collections.emptyList(), argumentNodes, null);
		ScriptMethod method = (ScriptMethod) selectMethod(ctx, callNode, nameNode, arguments);
		List<Value> argumentValues = arguments.completeLambdas(ctx, method);
		if (!ctx.isExecuteSideEffects() || containsIndeterminate(argumentValues)) {
			return method.getReturnType() == void.class ? Value.VOID : Value.indeterminate(method.getGenericReturnType());
		}
		Object[] argumentArray;
		try {
			argumentArray = createArgumentArray(ctx, method, argumentValues);
		} catch (RuntimeException e) {
			throw new Signals.ScriptException(callNode, e);
		}
		return ScriptMethods.call(ctx, callNode, method, argumentArray);
	}

	/*
	 * Constructors
	 */
	static Value callConstructor(Context ctx, Node callNode, Node typeNode, JavaType type, List<Node> argumentNodes) {
		Class<?> clazz = type.toClass();
		if (clazz.isPrimitive() || clazz.isArray()) {
			throw ctx.error(typeNode, "Cannot instantiate '" + JavaTypes.of(clazz).getName() + "' with 'new'");
		}
		if (clazz.isInterface() || Modifier.isAbstract(clazz.getModifiers())) {
			throw ctx.error(typeNode, "Cannot instantiate abstract class or interface '" + clazz.getName() + "'");
		}
		if (clazz.getEnclosingClass() != null && !Modifier.isStatic(clazz.getModifiers())) {
			throw ctx.error(typeNode, "Cannot instantiate non-static inner class '" + clazz.getName() + "'");
		}
		List<Constructor<?>> constructors = ConstructorScannerBuilder.create()
			.minimumAccessModifier(ctx.getSettings().getMinimumMethodAccessModifier())
			.build()
			.getConstructors(clazz);
		if (constructors.isEmpty()) {
			throw ctx.error(typeNode, "Class '" + clazz.getName() + "' has no visible constructor");
		}
		Arguments arguments = evaluateArguments(ctx, callNode, JavaExecutable.ofAll(constructors), type, Collections.emptyList(), argumentNodes, null);
		GeneralizedExecutable selectedConstructor = selectExecutable(ctx, callNode, typeNode, arguments,
			"No constructor matches the given arguments", "Ambiguous constructor call");
		ctx.recordConstruct(typeNode, callNode, selectedConstructor.getWrappedExecutable(), AccessKind.CALL, null,
			() -> KnownValues.ofCall(ctx, callNode, selectedConstructor, null, argumentNodes, arguments.values));
		List<Value> argumentValues = arguments.completeLambdas(ctx, selectedConstructor);
		JavaType resultType = arguments.getResultType(selectedConstructor);
		if (!ctx.isExecuteSideEffects() || containsIndeterminate(argumentValues)) {
			return Value.indeterminate(resultType);
		}
		Object result = invoke(ctx, callNode, typeNode, selectedConstructor, null, argumentValues);
		return Value.of(result, resultType);
	}

	/*
	 * Arguments and overload resolution
	 */

	/**
	 * Evaluates the arguments one after another. The expectation of an argument consists of the parameter
	 * types of all executables that still accept the previous arguments. Lambdas and method references are
	 * evaluated after the overload resolution because their types depend on it. The left side of a method
	 * reference is evaluated in argument order, though.
	 *
	 * @param targetType	see {@link Executables#getReturnType}
	 * @param typeArguments	see {@link Executables#getCallTypes}
	 */
	static Arguments evaluateArguments(Context ctx, Node callNode, List<GeneralizedExecutable> executables, @Nullable JavaType targetType, List<JavaType> typeArguments, List<Node> argumentNodes, @Nullable Object callerObject) {
		CallInference inference = CallInference.create(ctx, callNode, executables, targetType, typeArguments);
		List<GeneralizedExecutable> candidates = new ArrayList<>(inference.getExecutables());
		List<Value> values = new ArrayList<>();
		List<Object> previousObjects = new ArrayList<>();
		Class<?>[] argumentTypes = new Class<?>[argumentNodes.size()];
		Map<Integer, MethodReferences.Target> methodReferences = new LinkedHashMap<>();
		for (int i = 0; i < argumentNodes.size(); i++) {
			int argIndex = i;
			Node argumentNode = argumentNodes.get(i);
			checkArgumentInfoRequest(ctx, callNode, i, executables, argumentTypes);
			candidates.removeIf(executable -> !Executables.isArgumentIndexValid(executable, argIndex));
			if (candidates.isEmpty()) {
				/*
				 * An empty first argument (e.g. "f(") may still become an empty argument list. After a comma,
				 * there is definitely one argument too many, which is reported at the call because the
				 * argument itself is incomplete.
				 */
				boolean mayBecomeEmptyArgumentList = i == 0 && argumentNode instanceof ErrorNode && argumentNode.getStart() == argumentNode.getEnd();
				throw ctx.error(mayBecomeEmptyArgumentList ? argumentNode : callNode, "No further arguments expected");
			}
			if (argumentNode instanceof LambdaNode) {
				int numParameters = ((LambdaNode) argumentNode).getParameters().size();
				retainForLambda(inference, candidates, argIndex, (LambdaNode) argumentNode);
				values.add(null);
				previousObjects.add(Value.INDETERMINATE);
				argumentTypes[i] = null;
				if (candidates.isEmpty()) {
					throw ctx.error(argumentNode, "No executable expects a lambda with " + numParameters + " parameters here");
				}
				continue;
			}
			List<JavaType> expectedTypes = getExpectedTypes(ctx, inference, candidates, argIndex, argumentNodes.size());
			CallerContext callerContext = new CallerContext(candidates, previousObjects, callerObject);
			Expectation expectation = new Expectation(expectedTypes, callerContext, null);
			if (argumentNode instanceof MethodReferenceNode) {
				MethodReferences.Target target = MethodReferences.prepare(ctx, (MethodReferenceNode) argumentNode, expectation);
				candidates.removeIf(executable -> !MethodReferences.isAcceptedByAny(target, Executables.getExpectedArgumentTypes(executable, argIndex, inference.getTypes(executable))));
				methodReferences.put(i, target);
				values.add(null);
				previousObjects.add(Value.INDETERMINATE);
				argumentTypes[i] = null;
				if (candidates.isEmpty()) {
					throw ctx.typeError(argumentNode, "No executable accepts the method reference " + target.describe() + " here", target.qualifier);
				}
				continue;
			}
			Value value = ctx.evaluateObject(argumentNode, expectation);
			Class<?> argumentType = ctx.getEffectiveType(value).toClass();
			if (!inference.checkArgumentType(i, TypeInference.getType(value.getDeclaredType()))) {
				candidates.clear();
				candidates.addAll(getApplicableExecutables(inference, argumentNodes, argumentTypes, methodReferences, i));
			}
			candidates.removeIf(executable -> !Executables.acceptsArgument(executable, argIndex, argumentType));
			if (candidates.isEmpty() && ctx.isLenient() && value.isIndeterminate()) {
				throw ctx.unresolvableUntilRuntime();
			}
			values.add(value);
			previousObjects.add(value.getObjectOrIndeterminate());
			argumentTypes[i] = argumentType;
			addConditionIfUnambiguous(inference, candidates, argIndex, argumentNodes.size(), value);
		}
		checkArgumentInfoRequest(ctx, callNode, argumentNodes.size(), executables, argumentTypes);
		candidates.removeIf(executable -> !Executables.acceptsNumberOfArguments(executable, argumentNodes.size()));
		return new Arguments(candidates, inference, argumentNodes, values, argumentTypes, methodReferences);
	}

	/**
	 * Returns the executables that accept the first {@code numArguments} arguments
	 */
	private static List<GeneralizedExecutable> getApplicableExecutables(CallInference inference, List<Node> argumentNodes, Class<?>[] argumentTypes, Map<Integer, MethodReferences.Target> methodReferences, int numArguments) {
		List<GeneralizedExecutable> result = new ArrayList<>(inference.getExecutables());
		result.removeIf(executable -> !Executables.isArgumentIndexValid(executable, numArguments));
		for (int i = 0; i < numArguments; i++) {
			int argIndex = i;
			Node argumentNode = argumentNodes.get(i);
			if (argumentNode instanceof LambdaNode) {
				retainForLambda(inference, result, argIndex, (LambdaNode) argumentNode);
			} else if (methodReferences.containsKey(i)) {
				result.removeIf(executable -> !MethodReferences.isAcceptedByAny(methodReferences.get(argIndex), Executables.getExpectedArgumentTypes(executable, argIndex, inference.getTypes(executable))));
			} else {
				result.removeIf(executable -> !Executables.acceptsArgument(executable, argIndex, argumentTypes[argIndex]));
			}
		}
		return result;
	}

	/**
	 * Returns the types that the remaining candidates expect. A text is complete unless it is being completed, so overloads
	 * with another number of parameters do not matter then.
	 */
	private static List<JavaType> getExpectedTypes(Context ctx, CallInference inference, List<GeneralizedExecutable> candidates, int argIndex, int numArguments) {
		List<GeneralizedExecutable> relevantCandidates = candidates;
		if (candidates.size() > 1 && ctx.run.caretPosition < 0) {
			List<GeneralizedExecutable> applicableCandidates = candidates.stream()
				.filter(candidate -> Executables.acceptsNumberOfArguments(candidate, numArguments))
				.collect(Collectors.toList());
			relevantCandidates = applicableCandidates.isEmpty() ? candidates : applicableCandidates;
		}
		return relevantCandidates.stream()
			.flatMap(candidate -> Executables.getExpectedArgumentTypes(candidate, argIndex, inference.getTypes(candidate)).stream())
			.distinct()
			.collect(Collectors.toList());
	}

	/**
	 * Ends the run with information about the executables if this argument has been requested
	 */
	private static void checkArgumentInfoRequest(Context ctx, Node callNode, int argIndex, List<GeneralizedExecutable> executables, Class<?>[] argumentTypes) {
		RunState run = ctx.run;
		if (run.argumentInfoCall != callNode || run.argumentInfoIndex != argIndex) {
			return;
		}
		Map<GeneralizedExecutable, Boolean> applicableExecutables = new LinkedHashMap<>();
		for (GeneralizedExecutable executable : executables) {
			boolean applicable = true;
			for (int i = 0; i < argIndex && applicable; i++) {
				Class<?> argumentType = argumentTypes[i];
				applicable = Executables.isArgumentIndexValid(executable, i)
					&& (argumentType == null && !Executables.getExpectedArgumentTypes(executable, i).isEmpty() || Executables.acceptsArgument(executable, i, argumentType));
			}
			applicableExecutables.put(executable, applicable);
		}
		Signals.CompletionFound result = new Signals.CompletionFound(Collections.emptyList());
		result.executableArgumentInfo = new ExecutableArgumentInfoImpl(argIndex, applicableExecutables);
		throw result;
	}

	/**
	 * Retains the executables that accept a lambda with this number of parameters. Among them, those are preferred whose
	 * functional method returns a value if and only if the body can.
	 */
	private static void retainForLambda(CallInference inference, List<GeneralizedExecutable> executables, int argIndex, LambdaNode lambda) {
		executables.removeIf(executable -> !Lambdas.isAcceptedByAny(lambda, Executables.getExpectedArgumentTypes(executable, argIndex, inference.getTypes(executable)), false));
		if (executables.size() <= 1) {
			return;
		}
		List<GeneralizedExecutable> compatibleExecutables = executables.stream()
			.filter(executable -> Lambdas.isAcceptedByAny(lambda, Executables.getExpectedArgumentTypes(executable, argIndex, inference.getTypes(executable)), true))
			.collect(Collectors.toList());
		if (!compatibleExecutables.isEmpty()) {
			executables.retainAll(compatibleExecutables);
		}
	}

	/**
	 * If only one executable is possible, an argument already determines its type variables for the following arguments:
	 * {@code c} is a {@code Channel} in {@code Collections.sort(channels, Comparator.comparing(c -> c.getName()))}
	 */
	private static void addConditionIfUnambiguous(CallInference inference, List<GeneralizedExecutable> candidates, int argIndex, int numArguments, Value argument) {
		List<GeneralizedExecutable> possibleExecutables = candidates.stream()
			.filter(candidate -> Executables.acceptsNumberOfArguments(candidate, numArguments))
			.collect(Collectors.toList());
		if (argIndex + 1 < numArguments && possibleExecutables.size() == 1) {
			GeneralizedExecutable executable = possibleExecutables.get(0);
			CallTypes types = inference.getTypes(executable);
			if (types.isGeneric()) {
				JavaType argumentType = argument.getDeclaredType();
				TypeInference.addAssignment(argumentType, Executables.getParameterType(executable, argIndex, types, argumentType));
			}
		}
	}

	private static GeneralizedExecutable selectMethod(Context ctx, Node callNode, NameNode nameNode, Arguments arguments) {
		return selectExecutable(ctx, callNode, nameNode, arguments,
			"No method '" + nameNode.getName() + "' matches the given arguments", "Ambiguous method call");
	}

	private static GeneralizedExecutable selectExecutable(Context ctx, Node callNode, Node nameNode, Arguments arguments, String noMatchMessage, String ambiguityMessage) {
		List<Object> cacheKey = Arrays.asList(arguments.inference.getTargetKey(), Arrays.asList(arguments.argumentTypes), arguments.candidates);
		List<GeneralizedExecutable> bestMatches = arguments.inference.isInferred()
			? arguments.candidates
			: ctx.run.cache.get(callNode, cacheKey, () -> getBestMatchingExecutables(ctx, arguments));
		if (bestMatches.size() > 1) {
			bestMatches = arguments.preferByFunctionResults(ctx, bestMatches);
		}
		Value[] involvedValues = arguments.values.toArray(new Value[0]);
		switch (bestMatches.size()) {
			case 0:
				throw ctx.typeError(nameNode, noMatchMessage, involvedValues);
			case 1:
				return bestMatches.get(0);
			default:
				throw ctx.typeError(nameNode, ambiguityMessage + ". Possible candidates are: " + Executables.formatAll(bestMatches), involvedValues);
		}
	}

	/**
	 * Returns the best executables among those whose parameter types fit the arguments, also considering type arguments: a number
	 * cannot be added to a {@code List<String>}. If only the type arguments prevent a call, then the wrong argument is reported.
	 */
	private static List<GeneralizedExecutable> getBestMatchingExecutables(Context ctx, Arguments arguments) {
		List<GeneralizedExecutable> candidates = arguments.candidates.stream()
			.filter(candidate -> findArgumentWithWrongType(arguments, candidate) < 0)
			.collect(Collectors.toList());
		List<GeneralizedExecutable> bestMatches = Executables.getBestMatchingExecutables(candidates, arguments.argumentTypes);
		if (bestMatches.isEmpty() && candidates.size() < arguments.candidates.size()) {
			List<GeneralizedExecutable> matchesWithoutTypeArguments = Executables.getBestMatchingExecutables(arguments.candidates, arguments.argumentTypes);
			if (!matchesWithoutTypeArguments.isEmpty()) {
				GeneralizedExecutable executable = matchesWithoutTypeArguments.get(0);
				int argIndex = findArgumentWithWrongType(arguments, executable);
				Value argument = arguments.values.get(argIndex);
				throw ctx.typeError(arguments.argumentNodes.get(argIndex), "Expected an argument of type '" + getParameterType(arguments, executable, argIndex).getName()
					+ "', but found '" + JavaTypes.of(arguments.argumentTypes[argIndex]).getName() + "'", argument);
			}
		}
		return bestMatches;
	}

	/**
	 * Returns the index of the first argument whose class does not fit the type of the parameter, or -1 if there is none. Type
	 * arguments of the argument itself do not matter: a {@code List<Integer>} fits a {@code List<String>}.
	 */
	private static int findArgumentWithWrongType(Arguments arguments, GeneralizedExecutable executable) {
		if (!Executables.acceptsNumberOfArguments(executable, arguments.values.size()) || arguments.inference.dependsOnArguments(executable)) {
			return -1;
		}
		for (int i = 0; i < arguments.values.size(); i++) {
			// lambdas and method references have no value yet
			if (arguments.values.get(i) != null) {
				Class<?> parameterClass = getParameterType(arguments, executable, i).toClass();
				if (parameterClass != null && !Conversions.isConvertible(arguments.argumentTypes[i], parameterClass)) {
					return i;
				}
			}
		}
		return -1;
	}

	private static JavaType getParameterType(Arguments arguments, GeneralizedExecutable executable, int argIndex) {
		return Executables.getParameterType(executable, argIndex, arguments.inference.getTypes(executable), JavaTypes.of(arguments.argumentTypes[argIndex]));
	}

	private static Object[] createArgumentArray(Context ctx, GeneralizedExecutable executable, List<Value> arguments) {
		List<Object> objects = new ArrayList<>();
		List<Class<?>> types = new ArrayList<>();
		for (Value argument : arguments) {
			objects.add(argument.getObject());
			types.add(ctx.getEffectiveType(argument).toClass());
		}
		return Executables.createArgumentArray(executable, objects, types);
	}

	private static Object invoke(Context ctx, Node callNode, Node nameNode, GeneralizedExecutable executable, @Nullable Object instance, List<Value> argumentValues) {
		Object[] arguments;
		try {
			arguments = createArgumentArray(ctx, executable, argumentValues);
		} catch (RuntimeException e) {
			throw new Signals.ScriptException(callNode, e);
		}
		try {
			return Executables.call(ctx, callNode, nameNode, executable, instance, arguments);
		} catch (NodeException | ExecutionAbortedError e) {
			// from this access or from a lambda the invoked code calls: scripts must not be able to catch it
			throw e;
		} catch (Throwable t) {
			throw new Signals.ScriptException(callNode, t);
		}
	}

	private static boolean containsIndeterminate(List<Value> values) {
		return values.stream().anyMatch(Value::isIndeterminate);
	}

	/**
	 * Returns the class whose members are accessed, or {@code null} for the null type
	 */
	@Nullable
	static Class<?> getTargetClass(Context ctx, Value target) {
		return getTargetType(ctx, target).toClass();
	}

	/**
	 * Returns the type whose members are accessed
	 */
	static JavaType getTargetType(Context ctx, Value target) {
		return target.getKind() == Value.Kind.TYPE ? target.getDeclaredType() : ctx.getEffectiveType(target);
	}

	/**
	 * For the literal {@code null}, which has no members at all, in contrast to a value that happens to be {@code null}
	 */
	static RuntimeException nullTypeTarget(Context ctx, Node node, String memberDescription) {
		return ctx.isExecution()
			? nullTarget(node, memberDescription)
			: ctx.error(node, createNullPointerException(memberDescription).getMessage());
	}

	/**
	 * For a value that is {@code null} in an execution. An analysis treats its members as unknown.
	 */
	static RuntimeException nullTarget(Node node, String memberDescription) {
		return new Signals.ScriptException(node, createNullPointerException(memberDescription));
	}

	private static NullPointerException createNullPointerException(String memberDescription) {
		return new NullPointerException("Cannot access " + memberDescription + " of null");
	}

	/**
	 * The evaluated arguments of a call. Lambdas and method references are represented by {@code null} until
	 * the executable has been selected.
	 */
	static final class Arguments
	{
		final List<GeneralizedExecutable>	candidates;
		final CallInference					inference;
		final List<Node>					argumentNodes;
		final List<Value>					values;
		final Class<?>[]					argumentTypes;
		final Map<Integer, MethodReferences.Target>	methodReferences;

		Arguments(List<GeneralizedExecutable> candidates, CallInference inference, List<Node> argumentNodes, List<Value> values, Class<?>[] argumentTypes, Map<Integer, MethodReferences.Target> methodReferences) {
			this.candidates = candidates;
			this.inference = inference;
			this.argumentNodes = argumentNodes;
			this.values = values;
			this.argumentTypes = argumentTypes;
			this.methodReferences = methodReferences;
		}

		/**
		 * If a lambda or method reference returns a value, then executables whose functional interface returns a value are
		 * preferred, e.g. {@code submit(Callable)} over {@code submit(Runnable)} (JLS 15.12.2.5)
		 */
		List<GeneralizedExecutable> preferByFunctionResults(Context ctx, List<GeneralizedExecutable> executables) {
			List<GeneralizedExecutable> result = executables;
			for (int i = 0; i < argumentNodes.size() && result.size() > 1; i++) {
				if (argumentNodes.get(i) instanceof LambdaNode) {
					result = preferByLambdaResult(ctx, result, i, (LambdaNode) argumentNodes.get(i));
				}
			}
			for (Map.Entry<Integer, MethodReferences.Target> entry : methodReferences.entrySet()) {
				int argIndex = entry.getKey();
				MethodReferences.Target target = entry.getValue();
				List<GeneralizedExecutable> preferred = result.stream()
					.filter(executable -> {
						JavaType type = MethodReferences.getAcceptingType(target, Executables.getExpectedArgumentTypes(executable, argIndex, inference.getTypes(executable)));
						return type != null && Lambdas.getFunctionalMethod(type.toClass()).getReturnType() != void.class && MethodReferences.matchesWithValue(target, type);
					})
					.collect(Collectors.toList());
				if (!preferred.isEmpty()) {
					result = preferred;
				}
			}
			return result;
		}

		private List<GeneralizedExecutable> preferByLambdaResult(Context ctx, List<GeneralizedExecutable> executables, int argIndex, LambdaNode lambda) {
			// the types in the body do not change anymore between two executions, but may do so while an analysis infers them
			Optional<Boolean> yieldsValue = ctx.isExecution()
				? ctx.run.cache.get(lambda, "yields value", () -> Optional.ofNullable(Lambdas.yieldsValue(ctx, lambda)))
				: Optional.ofNullable(Lambdas.yieldsValue(ctx, lambda));
			if (!yieldsValue.isPresent()) {
				return executables;
			}
			List<GeneralizedExecutable> preferred = executables.stream()
				.filter(executable -> {
					Method method = Lambdas.getFunctionalMethod(getFunctionType(executable, argIndex, inference.getTypes(executable)).toClass());
					return method != null && (method.getReturnType() != void.class) == yieldsValue.get();
				})
				.collect(Collectors.toList());
			return preferred.isEmpty() ? executables : preferred;
		}

		/**
		 * Evaluates the lambdas and method references with the parameter types of the selected executable. If the
		 * executable is generic, the arguments determine its type variables: first the ordinary arguments, then the declared
		 * parameter types of the lambdas and the classes of the method references, then their results. A lambda whose
		 * parameter types are not known yet is evaluated after the others.
		 */
		List<Value> completeLambdas(Context ctx, GeneralizedExecutable executable) {
			CallTypes types = inference.getTypes(executable);
			List<Integer> functionIndices = new ArrayList<>();
			Map<Integer, JavaType> functionTypes = new HashMap<>();
			for (int i = 0; i < values.size(); i++) {
				Value value = values.get(i);
				if (value == null) {
					functionIndices.add(i);
					functionTypes.put(i, getFunctionType(executable, i, types));
				} else if (types.isGeneric() || TypeInference.isOpen(value.getDeclaredType())) {
					JavaType argumentType = value.getDeclaredType();
					TypeInference.addAssignment(argumentType, Executables.getParameterType(executable, i, types, argumentType));
				}
			}
			if (types.isGeneric()) {
				functionIndices.forEach(i -> addParameterConditions(ctx, i, functionTypes.get(i)));
			}
			List<Value> result = new ArrayList<>(values);
			while (!functionIndices.isEmpty()) {
				Integer index = functionIndices.stream()
					.filter(i -> hasKnownParameterTypes(functionTypes.get(i)))
					.findFirst()
					.orElse(functionIndices.get(0));
				functionIndices.remove(index);
				Expectation expectation = Expectation.of(functionTypes.get(index));
				MethodReferences.Target methodReference = methodReferences.get(index);
				result.set(index, methodReference != null
					? MethodReferences.create(ctx, methodReference, expectation)
					: ctx.evaluateObject(argumentNodes.get(index), expectation));
			}
			return result;
		}

		private JavaType getFunctionType(GeneralizedExecutable executable, int argIndex, CallTypes types) {
			List<JavaType> parameterTypes = Executables.getExpectedArgumentTypes(executable, argIndex, types);
			MethodReferences.Target methodReference = methodReferences.get(argIndex);
			JavaType functionType = methodReference != null
				? MethodReferences.getAcceptingType(methodReference, parameterTypes)
				: parameterTypes.stream().filter(type -> Lambdas.getFunctionalMethod(type.toClass()) != null).findFirst().orElse(null);
			// a type variable that is a functional interface has got it from the expected type or another argument
			return functionType == null ? JavaTypes.OBJECT : TypeInference.isOpenVariable(functionType) ? TypeInference.getType(functionType) : functionType;
		}

		private void addParameterConditions(Context ctx, int argIndex, JavaType functionType) {
			MethodReferences.Target methodReference = methodReferences.get(argIndex);
			if (methodReference != null) {
				MethodReferences.addParameterConditions(methodReference, functionType);
			} else {
				Lambdas.addParameterConditions(ctx, (LambdaNode) argumentNodes.get(argIndex), functionType);
			}
		}

		private static boolean hasKnownParameterTypes(JavaType functionType) {
			Method method = Lambdas.getFunctionalMethod(functionType.toClass());
			return method == null || !TypeInference.isOpen(functionType)
				|| GenericTypes.getFunctionParameterTypes(functionType, method).stream().allMatch(TypeInference::isKnown);
		}

		/**
		 * Returns the type of the result after {@link #completeLambdas}
		 */
		JavaType getResultType(GeneralizedExecutable executable) {
			return inference.getResultType(executable, values);
		}
	}
}
