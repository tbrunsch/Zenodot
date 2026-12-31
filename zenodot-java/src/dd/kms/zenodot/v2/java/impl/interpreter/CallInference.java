package dd.kms.zenodot.v2.java.impl.interpreter;

import com.google.common.primitives.Primitives;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.java.api.eval.Expectation;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.common.GeneralizedExecutable;
import dd.kms.zenodot.v2.java.types.CallTypes;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.TypeInference;

import java.util.*;
import java.util.stream.Collectors;

/**
 * The types of the parameters and results of the executables that a call may refer to. Generic executables get open type
 * variables, which the arguments and the expected type determine (see {@link TypeInference}).<br>
 * <br>
 * Under static typing, the types of a call hardly ever change between executions. They are cached together with the
 * argument types and are used again as long as the arguments still have these types. An execution with runtime types
 * infers them each time.
 */
final class CallInference
{
	private static final String	CALL_TYPES		= "call types";
	private static final String	INFERRED_CALL	= "inferred call";

	private final Context								ctx;
	private final Node									callNode;
	private final List<GeneralizedExecutable>			executables;
	@Nullable
	private final JavaType								targetType;

	/**
	 * The explicit type arguments. They are the same for all executions of a call.
	 */
	private final List<JavaType>						typeArguments;

	/**
	 * Identifies the target type in the {@link ResolutionCache}, which must not contain open types
	 */
	@Nullable
	private final Object								targetKey;

	/**
	 * The types of the executables that are not generic
	 */
	private final Map<GeneralizedExecutable, CallTypes>	cachedTypes;
	private final Map<GeneralizedExecutable, CallTypes>	openTypes	= new HashMap<>();

	/**
	 * The result of a previous inference, or {@code null} if the types must be inferred
	 */
	@Nullable
	private InferredCall								inferredCall;

	private CallInference(Context ctx, Node callNode, List<GeneralizedExecutable> executables, @Nullable JavaType targetType, List<JavaType> typeArguments, @Nullable Object targetKey, Map<GeneralizedExecutable, CallTypes> cachedTypes) {
		this.ctx = ctx;
		this.callNode = callNode;
		this.executables = executables;
		this.targetType = targetType;
		this.typeArguments = typeArguments;
		this.targetKey = targetKey;
		this.cachedTypes = cachedTypes;
	}

	/**
	 * @param targetType	see {@link Executables#getCallTypes}
	 * @param typeArguments	see {@link Executables#getCallTypes}
	 */
	static CallInference create(Context ctx, Node callNode, List<GeneralizedExecutable> executables, @Nullable JavaType targetType, List<JavaType> typeArguments) {
		boolean isDiamond = targetType != null && TypeInference.isOpen(targetType);
		Object targetKey = isDiamond ? targetType.toClass() : targetType;
		Map<GeneralizedExecutable, CallTypes> cachedTypes = ctx.run.cache.get(callNode, Arrays.asList(CALL_TYPES, targetKey), () -> {
			Map<GeneralizedExecutable, CallTypes> types = new HashMap<>();
			for (GeneralizedExecutable executable : executables) {
				if (!Executables.isGeneric(executable.getWrappedExecutable(), targetType)) {
					types.put(executable, Executables.getCallTypes(executable, targetType, typeArguments));
				}
			}
			return types;
		});
		CallInference inference = new CallInference(ctx, callNode, executables, targetType, typeArguments, targetKey, cachedTypes);
		if (cachedTypes.size() < executables.size() && ctx.isExecution() && !ctx.isUseRuntimeTypes() && !isResultOpen(ctx)) {
			InferredCall inferredCall = ctx.run.cache.getIfPresent(callNode, getInferredCallKey(ctx, targetKey));
			// an extension can call several methods for one node
			inference.inferredCall = inferredCall != null && executables.contains(inferredCall.executable) ? inferredCall : null;
		}
		return inference;
	}

	/**
	 * Returns the executables to consider: only one if the types are known from a previous inference
	 */
	List<GeneralizedExecutable> getExecutables() {
		return inferredCall != null ? Collections.singletonList(inferredCall.executable) : executables;
	}

	/**
	 * Whether the arguments determine the types of the parameters, as in {@code Arrays.asList(1, 2)}. Then every argument fits them.
	 */
	boolean dependsOnArguments(GeneralizedExecutable executable) {
		return typeArguments.isEmpty() && Executables.isGeneric(executable.getWrappedExecutable(), targetType);
	}

	boolean isInferred() {
		return inferredCall != null;
	}

	/**
	 * Checks whether the previous inference is still valid for an argument. The type can differ if the handler of an
	 * extension returns another type than in the analysis, or if a lambda was analysed before its parameter types were known.
	 *
	 * @return	false if the types must be inferred again, so that all executables have to be considered
	 */
	boolean checkArgumentType(int argIndex, JavaType argumentType) {
		if (inferredCall != null && !argumentType.equals(inferredCall.argumentTypes.get(argIndex))) {
			inferredCall = null;
			return false;
		}
		return true;
	}

	@Nullable
	Object getTargetKey() {
		return targetKey;
	}

	CallTypes getTypes(GeneralizedExecutable executable) {
		CallTypes types = inferredCall != null ? inferredCall.types : cachedTypes.get(executable);
		if (types == null) {
			types = openTypes.get(executable);
		}
		if (types == null) {
			types = Executables.getCallTypes(executable, targetType, typeArguments);
			openTypes.put(executable, types);
			addExpectedType(ctx, types);
		}
		return types;
	}

	/**
	 * Adds the condition that the result must fit the expected type. If the call is an argument of an overloaded method,
	 * there can be several expected types. Then the condition is only added if exactly one of them is possible.<br>
	 * If the expected type is open, only what is known about it at the moment is considered: this executable may not be
	 * selected, so it must not add conditions to the outer call. The outer call adds them for the type of the argument.
	 */
	private static void addExpectedType(Context ctx, CallTypes types) {
		List<JavaType> expectedTypes = getTargetTypes(ctx);
		JavaType returnType = types.getReturnType();
		Class<?> returnClass = returnType.toClass();
		if (!types.isGeneric() || expectedTypes.isEmpty() || returnClass == void.class) {
			return;
		}
		List<JavaType> possibleTypes = expectedTypes.stream()
			.filter(type -> type.toClass() != null && Primitives.wrap(type.toClass()).isAssignableFrom(Primitives.wrap(returnClass)))
			.collect(Collectors.toList());
		if (possibleTypes.isEmpty() && TypeInference.isOpenVariable(returnType)) {
			possibleTypes = expectedTypes;
		}
		if (possibleTypes.size() == 1) {
			TypeInference.addAssignment(returnType, TypeInference.getExpectedType(possibleTypes.get(0)));
		}
	}

	/**
	 * Returns the type of the result after all conditions have been added. If the call is an argument of another generic
	 * call, its type variables stay open, because the other call can determine them.
	 *
	 * @param arguments	the arguments, with {@code null} for lambdas and method references
	 */
	JavaType getResultType(GeneralizedExecutable executable, List<Value> arguments) {
		CallTypes types = getTypes(executable);
		if (!types.isGeneric() || isResultOpen(ctx)) {
			return types.getReturnType();
		}
		JavaType resultType = TypeInference.close(types.getReturnType());
		if (!ctx.isUseRuntimeTypes()) {
			List<JavaType> argumentTypes = arguments.stream()
				.map(argument -> argument == null ? null : TypeInference.getType(argument.getDeclaredType()))
				.collect(Collectors.toList());
			ctx.run.cache.put(callNode, getInferredCallKey(ctx, targetKey), new InferredCall(executable, types.close(), argumentTypes));
		}
		return resultType;
	}

	private static List<Object> getInferredCallKey(Context ctx, @Nullable Object targetKey) {
		return Arrays.asList(INFERRED_CALL, targetKey, getTargetTypes(ctx).stream().map(TypeInference::getType).collect(Collectors.toList()));
	}

	private static boolean isResultOpen(Context ctx) {
		return getTargetTypes(ctx).stream().anyMatch(TypeInference::isOpen);
	}

	/**
	 * Returns the expected types if they are target types in the sense of Java. A cast is none for a generic call.
	 */
	private static List<JavaType> getTargetTypes(Context ctx) {
		Expectation expectation = ctx.getExpectation();
		List<JavaType> expectedTypes = expectation.getExpectedTypes();
		return expectedTypes == null || expectation.getKind() != Expectation.Kind.ASSIGNMENT_OR_INVOCATION ? Collections.emptyList() : expectedTypes;
	}

	/**
	 * The selected executable, its types without open type variables, and the types of the arguments they follow from
	 */
	private static final class InferredCall
	{
		final GeneralizedExecutable	executable;
		final CallTypes				types;
		final List<JavaType>		argumentTypes;

		InferredCall(GeneralizedExecutable executable, CallTypes types, List<JavaType> argumentTypes) {
			this.executable = executable;
			this.types = types;
			this.argumentTypes = argumentTypes;
		}
	}
}
