package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.eval.ExecutionBudget;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.java.api.eval.Expectation;
import dd.kms.zenodot.v2.java.api.eval.JavaTypes;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.common.ReflectionUtils;
import dd.kms.zenodot.v2.java.syntax.nodes.BlockNode;
import dd.kms.zenodot.v2.java.syntax.nodes.LambdaNode;
import dd.kms.zenodot.v2.java.syntax.nodes.LambdaParameterNode;
import dd.kms.zenodot.v2.java.syntax.nodes.TypeNode;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;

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
		Class<?> functionalInterface = findFunctionalInterface(expectation, parameters.size());
		if (functionalInterface == null) {
			// analyse the body anyway for code completion
			if (ctx.containsCompletionTarget(node)) {
				analyseBody(ctx, node, new Class<?>[parameters.size()], null);
			}
			throw ctx.error(node, "A lambda requires a functional interface with " + parameters.size() + " parameters as target type");
		}
		Method method = getFunctionalMethod(functionalInterface);
		Class<?>[] parameterTypes = getParameterTypes(ctx, node, method, expectation.getLambdaParameterTypes());

		if (!ctx.isExecution() || !ctx.run.cache.contains(node, functionalInterface)) {
			analyseBody(ctx, node, parameterTypes, method.getReturnType());
			if (ctx.isExecution()) {
				// the analysis succeeded, so it need not be repeated for the next lambda created at this node
				ctx.run.cache.put(node, functionalInterface, Boolean.TRUE);
			}
		}
		if (!ctx.isExecution()) {
			return Value.indeterminate(JavaTypes.of(functionalInterface));
		}
		Object proxy = createProxy(ctx, node, functionalInterface, method, parameterTypes);
		return Value.of(proxy, JavaTypes.of(functionalInterface));
	}

	@Nullable
	private static Class<?> findFunctionalInterface(Expectation expectation, int numParameters) {
		List<Class<?>> expectedTypes = expectation.getExpectedTypes();
		if (expectedTypes == null || expectation.getKind() == Expectation.Kind.HINT) {
			// a hint is no target type, e.g. for the operand of a unary operator
			return null;
		}
		for (Class<?> expectedType : expectedTypes) {
			Method method = getFunctionalMethod(expectedType);
			if (method != null && method.getParameterCount() == numParameters) {
				return expectedType;
			}
		}
		return null;
	}

	private static Class<?>[] getParameterTypes(Context ctx, LambdaNode node, Method method, @Nullable Class<?>[] overriddenParameterTypes) {
		Class<?>[] parameterTypes = overriddenParameterTypes != null ? overriddenParameterTypes : method.getParameterTypes();
		List<LambdaParameterNode> parameters = node.getParameters();
		if (parameterTypes.length != parameters.size()) {
			throw ctx.error(node, "Expected " + parameterTypes.length + " lambda parameters, but found " + parameters.size());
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
		Class<?>[] result = parameterTypes.clone();
		for (int i = 0; i < parameters.size(); i++) {
			LambdaParameterNode parameter = parameters.get(i);
			if (parameter.getType() != null && !isVar[i]) {
				Class<?> declaredType = Types.resolve(ctx, parameter.getType());
				if (!declaredType.isAssignableFrom(parameterTypes[i]) && !parameterTypes[i].isAssignableFrom(declaredType)) {
					throw ctx.error(parameter, "Lambda parameter type '" + JavaTypes.of(declaredType).getName() + "' is incompatible with '" + JavaTypes.of(parameterTypes[i]).getName() + "'");
				}
				result[i] = declaredType;
			}
		}
		return result;
	}

	/**
	 * Analyses the body once types-only to detect errors and to allow code completion within the body
	 */
	private static void analyseBody(Context ctx, LambdaNode node, Class<?>[] parameterTypes, @Nullable Class<?> returnType) {
		Context bodyCtx = ctx.withNewScope().typesOnly();
		List<LambdaParameterNode> parameters = node.getParameters();
		for (int i = 0; i < parameters.size(); i++) {
			Class<?> parameterType = parameterTypes[i] != null ? parameterTypes[i] : Object.class;
			bodyCtx.declareVariable(parameters.get(i), parameters.get(i).getName().getName(), Value.indeterminate(JavaTypes.of(parameterType)), false);
		}
		Node body = node.getBody();
		bodyCtx = bodyCtx.withJumpTargets(JumpTargets.lambdaBody(getReturnExpectation(returnType)));
		if (body instanceof BlockNode) {
			bodyCtx.evaluate(body);
			return;
		}
		Value result = bodyCtx.evaluate(body, returnType == null || returnType == void.class ? Expectation.NONE : Expectation.of(returnType));
		ctx.run.lambdaResultTypes.put(node, returnType != void.class && result.getKind() == Value.Kind.OBJECT ? bodyCtx.getEffectiveType(result).toClass() : void.class);
		if (returnType == null || returnType == void.class) {
			return;
		}
		if (result.getKind() != Value.Kind.OBJECT) {
			throw ctx.error(body, "The lambda must return a value of type '" + JavaTypes.of(returnType).getName() + "'");
		}
		Operators.convertForAssignment(bodyCtx, body, result, JavaTypes.of(returnType));
	}

	private static Expectation getReturnExpectation(@Nullable Class<?> returnType) {
		return returnType == null || returnType == void.class ? Expectation.NONE : Expectation.of(returnType);
	}

	private static Object createProxy(Context ctx, LambdaNode node, Class<?> functionalInterface, Method functionalMethod, Class<?>[] parameterTypes) {
		Context captureCtx = ctx;
		return createProxy(functionalInterface, functionalMethod, "Lambda (" + functionalInterface.getName() + ")",
			arguments -> invokeBody(captureCtx, node, parameterTypes, functionalMethod.getReturnType(), arguments));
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
	 * {@code toString}, {@code hashCode} and {@code equals}. Lambdas and method references use it.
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
			if (!method.getName().equals(functionalMethod.getName()) || method.getParameterCount() != functionalMethod.getParameterCount()) {
				throw new UnsupportedOperationException("Zenodot lambdas and method references only implement the method '" + functionalMethod.getName() + "' of '" + functionalInterface.getName() + "'");
			}
			return body.invoke(arguments);
		});
	}

	/**
	 * The budget of a lambda called after its run, see {@link #invokeBody}
	 */
	private static final ThreadLocal<ExecutionBudget>	CALL_BUDGET	= new ThreadLocal<>();

	/**
	 * While the run that created the lambda is active, the body counts against the budget of that run. A call after
	 * the run gets its own budget with the same limits. Lambdas it calls, directly or through Java code, share that
	 * budget, so nested lambdas cannot multiply the limits.
	 */
	private static Object invokeBody(Context captureCtx, LambdaNode node, Class<?>[] parameterTypes, Class<?> returnType, Object[] arguments) throws Throwable {
		if (!captureCtx.budget.isFinished()) {
			return evaluateBody(captureCtx, node, parameterTypes, returnType, arguments);
		}
		ExecutionBudget callBudget = CALL_BUDGET.get();
		if (callBudget != null) {
			return evaluateBody(captureCtx.withBudget(callBudget), node, parameterTypes, returnType, arguments);
		}
		callBudget = captureCtx.budget.restart();
		CALL_BUDGET.set(callBudget);
		try {
			return evaluateBody(captureCtx.withBudget(callBudget), node, parameterTypes, returnType, arguments);
		} finally {
			callBudget.finish();
			CALL_BUDGET.remove();
		}
	}

	private static Object evaluateBody(Context ctx, LambdaNode node, Class<?>[] parameterTypes, Class<?> returnType, Object[] arguments) throws Throwable {
		Context bodyCtx = ctx.withNewScope();
		List<LambdaParameterNode> parameters = node.getParameters();
		for (int i = 0; i < parameters.size(); i++) {
			bodyCtx.declareVariable(parameters.get(i), parameters.get(i).getName().getName(), Value.of(arguments[i], JavaTypes.of(parameterTypes[i])), false);
		}
		Node body = node.getBody();
		Object result;
		try {
			// the expectation types lambdas and method references returned by the body
			Expectation returnExpectation = getReturnExpectation(returnType);
			bodyCtx = bodyCtx.withJumpTargets(JumpTargets.lambdaBody(returnExpectation));
			if (body instanceof BlockNode) {
				bodyCtx.evaluate(body);
				result = null;
			} else {
				result = bodyCtx.evaluate(body, returnExpectation).getObject();
			}
		} catch (Signals.ReturnSignal returnSignal) {
			result = returnSignal.value.getObject();
		} catch (Signals.ScriptException e) {
			// the exception thrown by the script, e.g. by a throw statement
			throw e.getThrown();
		}
		if (returnType == void.class) {
			return null;
		}
		return ReflectionUtils.convertTo(result, returnType, false);
	}
}
