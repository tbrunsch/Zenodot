package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.eval.RunGuard;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.java.api.LambdaExecutionException;
import dd.kms.zenodot.v2.java.api.eval.Expectation;
import dd.kms.zenodot.v2.java.api.eval.NodeException;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.common.ReflectionUtils;
import dd.kms.zenodot.v2.java.impl.common.Conversions;
import dd.kms.zenodot.v2.java.syntax.nodes.BlockNode;
import dd.kms.zenodot.v2.java.syntax.nodes.LambdaNode;
import dd.kms.zenodot.v2.java.syntax.nodes.LambdaParameterNode;
import dd.kms.zenodot.v2.java.syntax.nodes.TypeNode;
import dd.kms.zenodot.v2.java.types.GenericTypes;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;
import dd.kms.zenodot.v2.java.types.TypeInference;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Lambdas: typing by the expected functional interface and creation of a proxy that evaluates the body
 */
final class Lambdas
{
	/**
	 * Returns the single abstract method of a functional interface, or {@code null} if {@code type} is none
	 */
	@Nullable
	static Method getFunctionalMethod(@Nullable Class<?> type) {
		if (type == null || !type.isInterface()) {
			return null;
		}
		List<Method> methods = ReflectionUtils.getUnimplementedMethods(type);
		return methods.size() == 1 ? methods.get(0) : null;
	}

	static Value evaluate(LambdaNode node, Context ctx) {
		Expectation expectation = ctx.getExpectation();
		List<LambdaParameterNode> parameters = node.getParameters();
		JavaType functionalInterface = findFunctionalInterface(expectation, parameters.size());
		if (functionalInterface == null) {
			// analyse the body anyway for code completion
			if (ctx.containsCompletionTarget(node)) {
				analyseBody(ctx, node, Collections.nCopies(parameters.size(), JavaTypes.OBJECT), JavaTypes.VOID);
			}
			throw ctx.error(node, "A lambda requires a functional interface with " + parameters.size() + " parameters as target type");
		}
		Method method = getFunctionalMethod(functionalInterface.toClass());
		List<JavaType> functionParameterTypes = getParameterTypes(functionalInterface, method, expectation).stream()
			.map(TypeInference::closeIfKnown)
			.collect(Collectors.toList());
		List<JavaType> parameterTypes = getParameterTypes(ctx, node, functionParameterTypes);
		JavaType returnType = GenericTypes.getFunctionReturnType(functionalInterface, method);

		boolean isOpen = TypeInference.isOpen(functionalInterface);
		if (!ctx.isExecution() || isOpen || !ctx.run.cache.contains(node, TypeInference.getType(functionalInterface))) {
			try {
				analyseBody(ctx, node, parameterTypes, returnType);
			} catch (Signals.UnresolvableUntilRuntime e) {
				if (!ctx.isExecution()) {
					throw e;
				}
				// dynamic typing: the call of the lambda resolves the member
			}
			if (ctx.isExecution() && !isOpen) {
				// the analysis succeeded, so it need not be repeated for the next lambda created at this node
				ctx.run.cache.put(node, TypeInference.getType(functionalInterface), Boolean.TRUE);
			}
		}
		if (!ctx.isExecution()) {
			return Value.indeterminate(functionalInterface);
		}
		Object proxy = createProxy(ctx, node, functionalInterface.toClass(), method, parameterTypes, TypeInference.getType(returnType));
		return Value.of(proxy, functionalInterface);
	}

	@Nullable
	private static JavaType findFunctionalInterface(Expectation expectation, int numParameters) {
		List<JavaType> expectedTypes = expectation.getExpectedTypes();
		if (expectedTypes == null || expectation.getKind() == Expectation.Kind.HINT) {
			// a hint is no target type, e.g. for the operand of a unary operator
			return null;
		}
		for (JavaType expectedType : expectedTypes) {
			Method method = getFunctionalMethod(expectedType.toClass());
			if (method != null && method.getParameterCount() == numParameters) {
				return expectedType;
			}
		}
		return null;
	}

	/**
	 * Returns the types of the parameters of the functional method, which the expectation may override
	 */
	static List<JavaType> getParameterTypes(JavaType functionalInterface, Method functionalMethod, Expectation expectation) {
		Class<?>[] overriddenParameterTypes = expectation.getLambdaParameterTypes();
		if (overriddenParameterTypes == null) {
			return GenericTypes.getFunctionParameterTypes(functionalInterface, functionalMethod);
		}
		List<JavaType> parameterTypes = new ArrayList<>();
		for (Class<?> parameterType : overriddenParameterTypes) {
			parameterTypes.add(JavaTypes.withUnknownArguments(parameterType));
		}
		return parameterTypes;
	}

	/**
	 * Returns whether the functional methods of {@code types} contain one that the lambda can implement as far as the
	 * number of parameters and, if {@code checkBody} is set, the body are concerned
	 */
	static boolean isAcceptedByAny(LambdaNode node, Collection<JavaType> types, boolean checkBody) {
		return types.stream().anyMatch(type -> {
			Method method = getFunctionalMethod(type.toClass());
			return method != null && method.getParameterCount() == node.getParameters().size()
				&& (!checkBody || (method.getReturnType() == void.class ? LambdaBodies.isVoidCompatible(node) : LambdaBodies.isValueCompatible(node)));
		});
	}

	/**
	 * Returns whether the body of a lambda yields a value, or {@code null} if that is not known because its parameters have
	 * no declared types. It matters if the body fits functional methods with and without a result, e.g. {@code () -> f()}.
	 */
	@Nullable
	static Boolean yieldsValue(Context ctx, LambdaNode node) {
		if (node.getBody() instanceof BlockNode) {
			return LambdaBodies.isValueCompatible(node);
		}
		Context bodyCtx = ctx.withNewScope().typesOnly();
		for (LambdaParameterNode parameter : node.getParameters()) {
			if (parameter.getType() == null || Types.isVar(ctx, parameter.getType())) {
				return null;
			}
			bodyCtx.declareVariable(parameter, parameter.getName().getName(), Value.indeterminate(Types.resolve(ctx, parameter.getType())), false);
		}
		try {
			return bodyCtx.evaluate(node.getBody()).getKind() == Value.Kind.OBJECT;
		} catch (NodeException | Signals.UnresolvableUntilRuntime e) {
			// the evaluation of the lambda reports the error
			return null;
		}
	}

	/**
	 * The declared types of the parameters can determine type variables of the call the lambda is passed to
	 */
	static void addParameterConditions(Context ctx, LambdaNode node, JavaType functionalInterface) {
		Method method = getFunctionalMethod(functionalInterface.toClass());
		List<LambdaParameterNode> parameters = node.getParameters();
		if (method == null || method.getParameterCount() != parameters.size()) {
			return;
		}
		List<JavaType> parameterTypes = GenericTypes.getFunctionParameterTypes(functionalInterface, method);
		for (int i = 0; i < parameters.size(); i++) {
			TypeNode type = parameters.get(i).getType();
			if (type != null && !Types.isVar(ctx, type)) {
				TypeInference.addEqual(parameterTypes.get(i), Types.resolve(ctx, type));
			}
		}
	}

	/**
	 * Returns the types of the lambda parameters: the declared type or, for implicitly typed parameters, the type in
	 * {@code parameterTypes}
	 */
	private static List<JavaType> getParameterTypes(Context ctx, LambdaNode node, List<JavaType> parameterTypes) {
		List<LambdaParameterNode> parameters = node.getParameters();
		if (parameterTypes.size() != parameters.size()) {
			throw ctx.error(node, "Expected " + parameterTypes.size() + " lambda parameters, but found " + parameters.size());
		}
		// a parameter declared with 'var' is implicitly typed
		boolean[] isVar = new boolean[parameters.size()];
		for (int i = 0; i < parameters.size(); i++) {
			TypeNode type = parameters.get(i).getType();
			isVar[i] = type != null && Types.isVar(ctx, type);
		}
		for (int i = 0; i < parameters.size(); i++) {
			if (isVar[i] != isVar[0]) {
				throw ctx.error(parameters.get(i), "'var' must be used for all lambda parameters or for none");
			}
		}
		List<JavaType> result = new ArrayList<>(parameterTypes);
		for (int i = 0; i < parameters.size(); i++) {
			LambdaParameterNode parameter = parameters.get(i);
			if (parameter.getType() != null && !isVar[i]) {
				JavaType declaredType = Types.resolve(ctx, parameter.getType());
				Class<?> declaredClass = declaredType.toClass();
				Class<?> parameterClass = parameterTypes.get(i).toClass();
				if (!declaredClass.isAssignableFrom(parameterClass) && !parameterClass.isAssignableFrom(declaredClass)) {
					throw ctx.error(parameter, "Lambda parameter type '" + declaredType.getName() + "' is incompatible with '" + parameterTypes.get(i).getName() + "'");
				}
				result.set(i, declaredType);
			}
		}
		return result;
	}

	/**
	 * Analyses the body once types-only to detect errors and to allow code completion within the body. When a lambda is
	 * created under dynamic typing, the runtime types of the values in its body are not known yet, so a member that the declared
	 * types do not have is no error.
	 *
	 * @throws Signals.UnresolvableUntilRuntime if the body contains such a member
	 */
	private static void analyseBody(Context ctx, LambdaNode node, List<JavaType> parameterTypes, JavaType returnType) {
		boolean dynamicTyping = ctx.isExecution() && ctx.getSettings().getEvaluationMode() == EvaluationMode.DYNAMIC_TYPING;
		Context bodyCtx = ctx.withNewScope().withPolicy(dynamicTyping ? ctx.policy.lenientTypesOnly() : ctx.policy.typesOnly());
		List<LambdaParameterNode> parameters = node.getParameters();
		for (int i = 0; i < parameters.size(); i++) {
			bodyCtx.declareVariable(parameters.get(i), parameters.get(i).getName().getName(), Value.indeterminate(parameterTypes.get(i)), false);
		}
		boolean isVoid = returnType.toClass() == void.class;
		Node body = node.getBody();
		List<JavaType> returnTypes = new ArrayList<>();
		bodyCtx = bodyCtx.withJumpTargets(JumpTargets.lambdaBody(getReturnExpectation(returnType), returnTypes));
		if (body instanceof BlockNode) {
			bodyCtx.evaluate(body);
			returnTypes.forEach(type -> TypeInference.addAssignment(type, returnType));
			if (isVoid && !LambdaBodies.isVoidCompatible(node)) {
				throw ctx.error(node, "The lambda must not return a value");
			}
			if (!isVoid && !LambdaBodies.isValueCompatible(node)) {
				throw ctx.error(node, "The lambda must return a value of type '" + returnType.getName() + "' or throw an exception on each path");
			}
			return;
		}
		Value result = bodyCtx.evaluate(body, getReturnExpectation(returnType));
		if (ctx.run.tolerant) {
			// an execution does not need the type, and lambdas may be created in several threads
			ctx.run.lambdaResultTypes.put(node, !isVoid && result.getKind() == Value.Kind.OBJECT ? bodyCtx.getEffectiveType(result).toClass() : void.class);
		}
		if (isVoid) {
			return;
		}
		if (result.getKind() != Value.Kind.OBJECT) {
			throw ctx.error(body, "The lambda must return a value of type '" + returnType.getName() + "'");
		}
		if (!TypeInference.isOpenVariable(returnType)) {
			Operators.convertForAssignment(bodyCtx, body, result, returnType);
		}
		TypeInference.addAssignment(result.getDeclaredType(), returnType);
	}

	private static Expectation getReturnExpectation(JavaType returnType) {
		return returnType.toClass() == void.class ? Expectation.NONE : Expectation.of(returnType);
	}

	private static Object createProxy(Context ctx, LambdaNode node, Class<?> functionalInterface, Method functionalMethod, List<JavaType> parameterTypes, JavaType returnType) {
		// the body can run in several threads
		assert ResolutionCache.isClosed(parameterTypes) && ResolutionCache.isClosed(returnType) : "Open type in a lambda";
		Context captureCtx = ctx;
		return createProxy(functionalInterface, functionalMethod, "Lambda (" + functionalInterface.getName() + ")",
			arguments -> invoke(captureCtx, bodyCtx -> evaluateBody(bodyCtx, node, parameterTypes, returnType, arguments)));
	}

	/**
	 * The code a proxy created by {@link #createProxy(Class, Method, String, ProxyBody)} executes when its
	 * functional method is called
	 */
	@FunctionalInterface
	interface ProxyBody
	{
		@Nullable
		Object invoke(Object[] arguments) throws Throwable;
	}

	/**
	 * Creates a proxy that implements the functional method of {@code functionalInterface} by {@code body}, and
	 * {@code toString}, {@code hashCode} and {@code equals}. Default methods are those of the interface. Lambdas and method references use it.
	 */
	static Object createProxy(Class<?> functionalInterface, Method functionalMethod, String description, ProxyBody body) {
		return Proxy.newProxyInstance(functionalInterface.getClassLoader(), new Class<?>[]{ functionalInterface }, (proxy, method, args) -> {
			Object[] arguments = args == null ? new Object[0] : args;
			switch (method.getName()) {
				case "toString":
					if (arguments.length == 0) {
						return description;
					}
					break;
				case "hashCode":
					if (arguments.length == 0) {
						return System.identityHashCode(proxy);
					}
					break;
				case "equals":
					if (arguments.length == 1) {
						return proxy == arguments[0];
					}
					break;
				default:
					break;
			}
			Method calledMethod = DefaultMethods.getMostSpecificMethod(functionalInterface, method);
			if (calledMethod.isDefault()) {
				return DefaultMethods.invoke(proxy, calledMethod, arguments);
			}
			if (!method.getName().equals(functionalMethod.getName()) || method.getParameterCount() != functionalMethod.getParameterCount()) {
				throw new UnsupportedOperationException("Zenodot lambdas and method references only implement the method '" + functionalMethod.getName() + "' of '" + functionalInterface.getName() + "'");
			}
			return body.invoke(arguments);
		});
	}

	/**
	 * The guard of a lambda or method reference called after its run, see {@link #invoke}
	 */
	private static final ThreadLocal<RunGuard>	CALL_GUARD	= new ThreadLocal<>();

	/**
	 * What a lambda or method reference does when it is called
	 */
	@FunctionalInterface
	interface FunctionBody
	{
		@Nullable
		Object evaluate(Context ctx) throws Throwable;
	}

	/**
	 * Evaluates the body of a lambda or method reference. While the run that created it is active, the body counts against the
	 * guard of that run. A call after the run gets its own guard, so that a denied access ends this call, but no later one. It has
	 * no timeout, because the timeout only limits the run of the script. Lambdas it calls, directly or through Java code, share
	 * the guard, so a denied access in one of them ends the whole call.
	 */
	@Nullable
	static Object invoke(Context captureCtx, FunctionBody body) throws Throwable {
		if (!captureCtx.guard.isFinished()) {
			return body.evaluate(captureCtx);
		}
		RunGuard callGuard = CALL_GUARD.get();
		if (callGuard != null) {
			return body.evaluate(captureCtx.withGuard(callGuard));
		}
		return RunGuard.run(Optional.empty(), guard -> {
			CALL_GUARD.set(guard);
			try {
				return evaluateAfterRun(captureCtx.withGuard(guard), body);
			} catch (NodeException e) {
				throw new LambdaExecutionException(Interpreter.toParseException(captureCtx.run.text, e));
			} finally {
				CALL_GUARD.remove();
			}
		});
	}

	@Nullable
	private static Object evaluateAfterRun(Context ctx, FunctionBody body) throws Throwable {
		try {
			return body.evaluate(ctx);
		} finally {
			// like at the end of a run
			ctx.guard.throwIfStopped();
		}
	}

	private static Object evaluateBody(Context ctx, LambdaNode node, List<JavaType> parameterTypes, JavaType returnType, Object[] arguments) throws Throwable {
		Context bodyCtx = ctx.forBody(ctx.scope.createChild());
		List<LambdaParameterNode> parameters = node.getParameters();
		for (int i = 0; i < parameters.size(); i++) {
			bodyCtx.declareVariable(parameters.get(i), parameters.get(i).getName().getName(), Value.of(arguments[i], parameterTypes.get(i)), false);
		}
		Node body = node.getBody();
		Object result;
		try {
			// the expectation types lambdas and method references returned by the body
			Expectation returnExpectation = getReturnExpectation(returnType);
			bodyCtx = bodyCtx.withJumpTargets(JumpTargets.lambdaBody(returnExpectation, null));
			if (body instanceof BlockNode) {
				bodyCtx.evaluate(body);
				result = null;
			} else {
				Value value = bodyCtx.evaluate(body, returnExpectation);
				if (value.getKind() == Value.Kind.OBJECT && returnType.toClass() != void.class) {
					value = Operators.convertForAssignment(bodyCtx, body, value, returnType);
				}
				result = value.getObject();
			}
		} catch (Signals.ReturnSignal returnSignal) {
			result = returnSignal.value.getObject();
		} catch (Signals.ScriptException e) {
			// the exception thrown by the script, e.g. by a throw statement
			throw e.getThrown();
		}
		return returnType.toClass() == void.class ? null : Conversions.convert(result, returnType.toClass());
	}
}
