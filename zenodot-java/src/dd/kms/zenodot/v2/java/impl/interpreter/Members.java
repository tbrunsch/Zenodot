package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.eval.ExecutionAbortedError;
import dd.kms.zenodot.v2.core.nodes.ErrorNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.java.api.completion.CallerContext;
import dd.kms.zenodot.v2.java.api.eval.Expectation;
import dd.kms.zenodot.v2.java.api.eval.JavaType;
import dd.kms.zenodot.v2.java.api.eval.JavaTypes;
import dd.kms.zenodot.v2.java.api.eval.NodeException;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.common.*;
import dd.kms.zenodot.v2.java.syntax.nodes.LambdaNode;
import dd.kms.zenodot.v2.java.syntax.nodes.MethodReferenceNode;

import java.lang.reflect.*;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Lookup and access of fields, methods and constructors
 */
final class Members
{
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

	static Value accessField(Context ctx, NameNode nameNode, Value target) {
		String name = nameNode.getName();
		GeneralizedField field = findField(ctx, target, name);
		if (field == null) {
			throw fieldNotFound(ctx, nameNode, target, name);
		}
		ctx.recordConstruct(nameNode, getConstruct(field));
		return readField(ctx, nameNode, field, target);
	}

	private static RuntimeException fieldNotFound(Context ctx, NameNode nameNode, Value target, String name) {
		Class<?> clazz = getTargetClass(ctx, target);
		if (clazz == null) {
			return nullTarget(ctx, nameNode, "field '" + name + "'");
		}
		if (ctx.isLenient() && target.isIndeterminate()) {
			return new Signals.UnresolvableUntilRuntime();
		}
		// distinguish between "unknown field" and "field not visible"
		boolean exists = !getFields(ctx, clazz, name, target.getKind() == Value.Kind.TYPE, false).isEmpty();
		return ctx.error(nameNode, exists ? "Field '" + name + "' is not visible" : "Unknown field '" + name + "'");
	}

	static Object getConstruct(GeneralizedField field) {
		Field wrappedField = field.getWrappedField();
		return wrappedField != null ? wrappedField : field;
	}

	static Value readField(Context ctx, Node node, GeneralizedField field, Value target) {
		boolean isStatic = Modifier.isStatic(field.getModifiers());
		JavaType fieldType = JavaTypes.of(field.getType());
		Object targetObject = isStatic ? null : target.getObject();
		Value.Setter setter = Modifier.isFinal(field.getModifiers()) ? null : createFieldSetter(ctx, node, field, targetObject);
		if (!ctx.isEvaluateValues() || targetObject == Value.INDETERMINATE) {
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
			if (!ctx.isExecution() && !ctx.isUseRuntimeTypes()) {
				// static typing only relies on declared types, so the value is treated as unknown
				return Value.of(Value.INDETERMINATE, fieldType, setter);
			}
			throw nullTarget(ctx, node, "field '" + field.getName() + "'");
		}
		ctx.beforeAccess(node, getConstruct(field), targetObject, new Object[0]);
		try {
			ReflectionUtils.tryMakeAccessible(field);
			return Value.of(field.get(targetObject), fieldType, setter);
		} catch (IllegalAccessException e) {
			throw ctx.error(node, "Cannot access field '" + field.getName() + "': " + e.getMessage(), e);
		} catch (Throwable t) {
			if (ctx.isExecution()) {
				throw new Signals.ScriptException(node, t);
			}
			return Value.of(Value.INDETERMINATE, fieldType, setter);
		}
	}

	private static Value.Setter createFieldSetter(Context ctx, Node node, GeneralizedField field, @Nullable Object targetObject) {
		boolean executeSideEffects = ctx.isExecuteSideEffects();
		return value -> {
			if (!executeSideEffects || value == Value.INDETERMINATE || targetObject == Value.INDETERMINATE) {
				return;
			}
			if (targetObject == null && !Modifier.isStatic(field.getModifiers())) {
				throw new NullPointerException("Cannot set field '" + field.getName() + "' of null");
			}
			ctx.beforeAccess(node, getConstruct(field), targetObject, new Object[]{ value });
			ReflectionUtils.tryMakeAccessible(field);
			field.set(targetObject, ReflectionUtils.convertTo(value, field.getType(), false));
		};
	}

	/*
	 * Methods
	 */
	static List<Method> getMethods(Context ctx, Class<?> clazz, @Nullable String name, boolean staticOnly, boolean considerMinimumAccessModifier) {
		MethodScannerBuilder builder = MethodScannerBuilder.create()
			.staticMode(staticOnly ? StaticMode.STATIC : StaticMode.BOTH)
			.minimumAccessModifier(considerMinimumAccessModifier ? ctx.getSettings().getMinimumMethodAccessModifier() : AccessModifier.PRIVATE);
		if (name != null) {
			builder.name(name);
		}
		return builder.build().getMethods(clazz);
	}

	/**
	 * Calls method {@code nameNode} on the target (an object or a type)
	 */
	static Value callMethod(Context ctx, Node callNode, NameNode nameNode, Value target, List<Node> argumentNodes) {
		String name = nameNode.getName();
		Class<?> clazz = getTargetClass(ctx, target);
		if (clazz == null) {
			throw nullTarget(ctx, nameNode, "method '" + name + "'");
		}
		boolean staticOnly = target.getKind() == Value.Kind.TYPE;
		List<Method> methods = getMethods(ctx, clazz, name, staticOnly, true);
		if (methods.isEmpty()) {
			if (ctx.isLenient() && target.isIndeterminate()) {
				throw new Signals.UnresolvableUntilRuntime();
			}
			boolean exists = !getMethods(ctx, clazz, name, staticOnly, false).isEmpty();
			throw ctx.error(nameNode, exists ? "Method '" + name + "' is not visible" : "Unknown method '" + name + "'");
		}
		Object callerObject = staticOnly ? null : target.getObject();
		return callMethod(ctx, callNode, nameNode, clazz, methods, callerObject, argumentNodes);
	}

	/**
	 * Selects one of the {@code methods} by the arguments and calls it
	 *
	 * @param clazz			the class the methods have been looked up in, or {@code null} if they come from
	 *						several classes (static imports)
	 * @param callerObject	the object for instance methods, or {@code null} for static methods
	 */
	static Value callMethod(Context ctx, Node callNode, NameNode nameNode, @Nullable Class<?> clazz, List<Method> methods, @Nullable Object callerObject, List<Node> argumentNodes) {
		Arguments arguments = evaluateArguments(ctx, callNode, JavaExecutable.ofAll(methods), argumentNodes, callerObject);
		GeneralizedExecutable selectedMethod = selectMethod(ctx, callNode, nameNode, clazz, arguments);
		Method method = (Method) selectedMethod.getWrappedExecutable();
		ctx.recordConstruct(nameNode, method);
		List<Value> argumentValues = arguments.completeLambdas(ctx, selectedMethod);

		boolean isStatic = Modifier.isStatic(method.getModifiers());
		Class<?> returnType = method.getReturnType();
		Object instance = isStatic ? null : callerObject;
		if (!ctx.isExecuteSideEffects() || instance == Value.INDETERMINATE || containsIndeterminate(argumentValues)) {
			return returnType == void.class ? Value.VOID : Value.indeterminate(JavaTypes.of(returnType));
		}
		if (!isStatic && instance == null) {
			throw nullTarget(ctx, nameNode, "method '" + nameNode.getName() + "'");
		}
		Object result = invoke(ctx, callNode, nameNode, method, instance, argumentValues);
		return returnType == void.class ? Value.VOID : Value.of(result, JavaTypes.of(returnType));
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
		Arguments arguments = evaluateArguments(ctx, callNode, new ArrayList<>(methods), argumentNodes, null);
		ScriptMethod method = (ScriptMethod) selectMethod(ctx, callNode, nameNode, null, arguments);
		List<Value> argumentValues = arguments.completeLambdas(ctx, method);
		Class<?> returnType = method.getReturnType();
		if (!ctx.isExecuteSideEffects() || containsIndeterminate(argumentValues)) {
			return returnType == void.class ? Value.VOID : Value.indeterminate(JavaTypes.of(returnType));
		}
		List<Object> objects = argumentValues.stream().map(Value::getObject).collect(Collectors.toList());
		Object[] argumentArray;
		try {
			argumentArray = Executables.createArgumentArray(method, objects);
		} catch (RuntimeException e) {
			throw new Signals.ScriptException(callNode, e);
		}
		return ScriptMethods.call(ctx, callNode, method, argumentArray);
	}

	/*
	 * Constructors
	 */
	static Value callConstructor(Context ctx, Node callNode, Node typeNode, Class<?> clazz, List<Node> argumentNodes) {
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
		Arguments arguments = evaluateArguments(ctx, callNode, JavaExecutable.ofAll(constructors), argumentNodes, null);
		GeneralizedExecutable selectedConstructor = selectExecutable(ctx, callNode, typeNode, clazz, arguments,
			"No constructor matches the given arguments", "Ambiguous constructor call");
		Executable constructor = selectedConstructor.getWrappedExecutable();
		ctx.recordConstruct(typeNode, constructor);
		List<Value> argumentValues = arguments.completeLambdas(ctx, selectedConstructor);
		JavaType type = JavaTypes.of(clazz);
		if (!ctx.isExecuteSideEffects() || containsIndeterminate(argumentValues)) {
			return Value.indeterminate(type);
		}
		Object result = invoke(ctx, callNode, typeNode, constructor, null, argumentValues);
		return Value.of(result, type);
	}

	/*
	 * Arguments and overload resolution
	 */

	/**
	 * Evaluates the arguments one after another. The expectation of an argument consists of the parameter
	 * types of all executables that still accept the previous arguments. Lambdas and method references are
	 * evaluated after the overload resolution because their types depend on it. The left side of a method
	 * reference is evaluated in argument order, though.
	 */
	static Arguments evaluateArguments(Context ctx, Node callNode, List<GeneralizedExecutable> executables, List<Node> argumentNodes, @Nullable Object callerObject) {
		List<GeneralizedExecutable> candidates = new ArrayList<>(executables);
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
				candidates.removeIf(executable -> !acceptsLambda(executable, argIndex, numParameters));
				values.add(null);
				previousObjects.add(Value.INDETERMINATE);
				argumentTypes[i] = null;
				if (candidates.isEmpty()) {
					throw ctx.error(argumentNode, "No executable expects a lambda with " + numParameters + " parameters here");
				}
				continue;
			}
			Set<Class<?>> expectedTypes = new LinkedHashSet<>();
			for (GeneralizedExecutable candidate : candidates) {
				expectedTypes.addAll(Executables.getExpectedArgumentTypes(candidate, argIndex));
			}
			CallerContext callerContext = createCallerContext(candidates, previousObjects, callerObject);
			Expectation expectation = new Expectation(new ArrayList<>(expectedTypes), callerContext, null);
			if (argumentNode instanceof MethodReferenceNode) {
				MethodReferences.Target target = MethodReferences.prepare(ctx, (MethodReferenceNode) argumentNode, expectation);
				candidates.removeIf(executable -> !MethodReferences.isAcceptedByAny(target, Executables.getExpectedArgumentTypes(executable, argIndex)));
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
			candidates.removeIf(executable -> !Executables.acceptsArgument(executable, argIndex, argumentType));
			if (candidates.isEmpty() && ctx.isLenient() && value.isIndeterminate()) {
				throw new Signals.UnresolvableUntilRuntime();
			}
			values.add(value);
			previousObjects.add(value.getObject());
			argumentTypes[i] = argumentType;
		}
		checkArgumentInfoRequest(ctx, callNode, argumentNodes.size(), executables, argumentTypes);
		candidates.removeIf(executable -> !Executables.acceptsNumberOfArguments(executable, argumentNodes.size()));
		return new Arguments(candidates, argumentNodes, values, argumentTypes, methodReferences);
	}

	/**
	 * Returns {@code null} for methods of the script: completion providers are registered for methods of classes
	 */
	@Nullable
	private static CallerContext createCallerContext(List<GeneralizedExecutable> candidates, List<Object> previousObjects, @Nullable Object callerObject) {
		if (!areJavaExecutables(candidates)) {
			return null;
		}
		List<Executable> executables = candidates.stream().map(GeneralizedExecutable::getWrappedExecutable).collect(Collectors.toList());
		return new CallerContext(executables, previousObjects, callerObject);
	}

	/**
	 * A call finds either only methods of the script or only executables of classes
	 */
	private static boolean areJavaExecutables(List<GeneralizedExecutable> executables) {
		return executables.stream().allMatch(executable -> executable.getWrappedExecutable() != null);
	}

	/**
	 * Ends the run with information about the executables if this argument has been requested
	 */
	private static void checkArgumentInfoRequest(Context ctx, Node callNode, int argIndex, List<GeneralizedExecutable> executables, Class<?>[] argumentTypes) {
		RunState run = ctx.run;
		if (run.argumentInfoCall != callNode || run.argumentInfoIndex != argIndex) {
			return;
		}
		if (!areJavaExecutables(executables)) {
			// ExecutableArgumentInfo can only describe executables of classes
			throw new Signals.CompletionFound(Collections.emptyList());
		}
		Map<Executable, Boolean> applicableExecutables = new LinkedHashMap<>();
		for (GeneralizedExecutable executable : executables) {
			boolean applicable = true;
			for (int i = 0; i < argIndex && applicable; i++) {
				Class<?> argumentType = argumentTypes[i];
				applicable = Executables.isArgumentIndexValid(executable, i)
					&& (argumentType == null && !Executables.getExpectedArgumentTypes(executable, i).isEmpty() || Executables.acceptsArgument(executable, i, argumentType));
			}
			applicableExecutables.put(executable.getWrappedExecutable(), applicable);
		}
		Signals.CompletionFound result = new Signals.CompletionFound(Collections.emptyList());
		result.executableArgumentInfo = new dd.kms.zenodot.v2.java.impl.result.ExecutableArgumentInfoImpl(argIndex, applicableExecutables);
		throw result;
	}

	private static boolean acceptsLambda(GeneralizedExecutable executable, int argIndex, int numParameters) {
		for (Class<?> expectedType : Executables.getExpectedArgumentTypes(executable, argIndex)) {
			Method method = Lambdas.getFunctionalMethod(expectedType);
			if (method != null && method.getParameterCount() == numParameters) {
				return true;
			}
		}
		return false;
	}

	private static GeneralizedExecutable selectMethod(Context ctx, Node callNode, NameNode nameNode, @Nullable Class<?> clazz, Arguments arguments) {
		return selectExecutable(ctx, callNode, nameNode, clazz, arguments,
			"No method '" + nameNode.getName() + "' matches the given arguments", "Ambiguous method call");
	}

	private static GeneralizedExecutable selectExecutable(Context ctx, Node callNode, Node nameNode, @Nullable Class<?> clazz, Arguments arguments, String noMatchMessage, String ambiguityMessage) {
		List<Object> cacheKey = Arrays.asList(clazz, Arrays.asList(arguments.argumentTypes), arguments.candidates.size());
		List<GeneralizedExecutable> bestMatches = ctx.run.cache.get(callNode, cacheKey, () -> Executables.getBestMatchingExecutables(arguments.candidates, arguments.argumentTypes));
		if (bestMatches.size() > 1) {
			bestMatches = arguments.preferValueReturningMethodReferences(bestMatches);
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

	private static Object invoke(Context ctx, Node callNode, Node nameNode, Executable executable, @Nullable Object instance, List<Value> argumentValues) {
		List<Object> objects = argumentValues.stream().map(Value::getObject).collect(Collectors.toList());
		Object[] arguments;
		try {
			arguments = Executables.createArgumentArray(executable, objects);
		} catch (RuntimeException e) {
			throw new Signals.ScriptException(callNode, e);
		}
		ctx.beforeAccess(nameNode, executable, instance, arguments);
		try {
			return Executables.invoke(executable, instance, arguments);
		} catch (InvocationTargetException e) {
			Throwable cause = e.getCause();
			if (cause instanceof NodeException) {
				/*
				 * an error in a lambda or method reference called by the invoked code, e.g. an access blocked by an
				 * access listener: it is no exception of the script, so the script must not be able to catch it
				 */
				throw (NodeException) cause;
			}
			if (cause instanceof ExecutionAbortedError) {
				// an abort in a lambda called by the invoked code: the script must not be able to catch it
				throw (ExecutionAbortedError) cause;
			}
			throw new Signals.ScriptException(callNode, cause);
		} catch (IllegalAccessException | AccessDeniedException e) {
			throw ctx.error(nameNode, "Cannot access " + Executables.format(executable) + ": " + e.getMessage(), e);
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
		return target.getKind() == Value.Kind.TYPE ? target.getDeclaredClass() : ctx.getEffectiveType(target).toClass();
	}

	static RuntimeException nullTarget(Context ctx, Node node, String memberDescription) {
		if (ctx.isExecution()) {
			return new Signals.ScriptException(node, new NullPointerException("Cannot access " + memberDescription + " of null"));
		}
		return ctx.error(node, "Cannot access " + memberDescription + " of null");
	}

	/**
	 * The evaluated arguments of a call. Lambdas and method references are represented by {@code null} until
	 * the executable has been selected.
	 */
	static final class Arguments
	{
		final List<GeneralizedExecutable>	candidates;
		final List<Node>					argumentNodes;
		final List<Value>					values;
		final Class<?>[]					argumentTypes;
		final Map<Integer, MethodReferences.Target>	methodReferences;

		Arguments(List<GeneralizedExecutable> candidates, List<Node> argumentNodes, List<Value> values, Class<?>[] argumentTypes, Map<Integer, MethodReferences.Target> methodReferences) {
			this.candidates = candidates;
			this.argumentNodes = argumentNodes;
			this.values = values;
			this.argumentTypes = argumentTypes;
			this.methodReferences = methodReferences;
		}

		/**
		 * If a method reference refers to a method that returns a value, then executables whose functional
		 * interface returns a value are preferred, e.g. {@code submit(Callable)} over {@code submit(Runnable)}
		 * (JLS 15.12.2.5)
		 */
		List<GeneralizedExecutable> preferValueReturningMethodReferences(List<GeneralizedExecutable> executables) {
			List<GeneralizedExecutable> result = executables;
			for (Map.Entry<Integer, MethodReferences.Target> entry : methodReferences.entrySet()) {
				int argIndex = entry.getKey();
				MethodReferences.Target target = entry.getValue();
				List<GeneralizedExecutable> preferred = result.stream()
					.filter(executable -> {
						Class<?> type = MethodReferences.getAcceptingType(target, Executables.getExpectedArgumentTypes(executable, argIndex));
						return type != null && Lambdas.getFunctionalMethod(type).getReturnType() != void.class && MethodReferences.matchesWithValue(target, type);
					})
					.collect(Collectors.toList());
				if (!preferred.isEmpty()) {
					result = preferred;
				}
			}
			return result;
		}

		/**
		 * Evaluates the lambdas with the parameter types of the selected executable and converts the
		 * arguments to them
		 */
		List<Value> completeLambdas(Context ctx, GeneralizedExecutable executable) {
			List<Value> result = new ArrayList<>(values.size());
			for (int i = 0; i < values.size(); i++) {
				Value value = values.get(i);
				MethodReferences.Target methodReference = methodReferences.get(i);
				if (methodReference != null) {
					Class<?> parameterType = MethodReferences.getAcceptingType(methodReference, Executables.getExpectedArgumentTypes(executable, i));
					value = MethodReferences.create(ctx, methodReference, Expectation.of(parameterType != null ? parameterType : Object.class));
				} else if (value == null) {
					Class<?> parameterType = Executables.getExpectedArgumentTypes(executable, i).stream()
						.filter(type -> Lambdas.getFunctionalMethod(type) != null)
						.findFirst()
						.orElse(Object.class);
					value = ctx.evaluateObject(argumentNodes.get(i), Expectation.of(parameterType));
				}
				result.add(value);
			}
			return result;
		}
	}
}
