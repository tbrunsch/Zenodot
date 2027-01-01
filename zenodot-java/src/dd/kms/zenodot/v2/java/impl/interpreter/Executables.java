package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.java.common.AccessDeniedException;
import dd.kms.zenodot.v2.java.common.GeneralizedExecutable;
import dd.kms.zenodot.v2.java.common.ReflectionUtils;
import dd.kms.zenodot.v2.java.impl.common.Conversions;
import dd.kms.zenodot.v2.java.impl.overloadresolution.OverloadResolver;
import dd.kms.zenodot.v2.java.types.CallTypes;
import dd.kms.zenodot.v2.java.types.GenericTypes;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;
import dd.kms.zenodot.v2.java.types.TypeInference;

import java.lang.reflect.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Utilities for the parameters and arguments of everything that can be called ({@link GeneralizedExecutable}), and
 * the invocation of methods and constructors. Ported from the old {@code ExecutableInfo} classes.
 */
final class Executables
{
	static boolean isArgumentIndexValid(GeneralizedExecutable executable, int argIndex) {
		return executable.isVarArgs() || argIndex < executable.getParameterTypes().length;
	}

	/**
	 * Types an argument with index {@code argIndex} may have. For the variadic parameter of a variadic
	 * executable, these are the array type and its component type.
	 */
	static List<Class<?>> getExpectedArgumentTypes(GeneralizedExecutable executable, int argIndex) {
		return getExpectedArgumentTypes(executable, argIndex, Arrays.asList(executable.getParameterTypes()), Class::getComponentType);
	}

	/**
	 * Like {@link #getExpectedArgumentTypes(GeneralizedExecutable, int)}, but with type arguments
	 */
	static List<JavaType> getExpectedArgumentTypes(GeneralizedExecutable executable, int argIndex, CallTypes types) {
		return getExpectedArgumentTypes(executable, argIndex, types.getParameterTypes(), JavaType::getComponentType);
	}

	/**
	 * Returns the type of the parameter that an argument of type {@code argumentType} is passed to: the array type or its
	 * component type for a variadic parameter
	 */
	static JavaType getParameterType(GeneralizedExecutable executable, int argIndex, CallTypes types, JavaType argumentType) {
		List<JavaType> parameterTypes = getExpectedArgumentTypes(executable, argIndex, types);
		return parameterTypes.stream()
			.filter(parameterType -> Conversions.isConvertible(argumentType.toClass(), parameterType.toClass()))
			.findFirst()
			.orElse(parameterTypes.get(parameterTypes.size() - 1));
	}

	/**
	 * Returns the types of the parameters and of the result with their type arguments. If the executable has type
	 * parameters or if the type arguments of {@code targetType} are open (diamond operator), then the types are open.
	 *
	 * @param targetType	the type an instance method is called on or a constructor creates. It is ignored for static methods
	 *						and methods of the script.
	 * @param typeArguments	the explicit type arguments of the call, empty if there are none, see {@link #retainForTypeArguments}
	 */
	static CallTypes getCallTypes(GeneralizedExecutable executable, @Nullable JavaType targetType, List<JavaType> typeArguments) {
		Executable wrappedExecutable = executable.getWrappedExecutable();
		return wrappedExecutable != null && isGeneric(wrappedExecutable, targetType)
			? TypeInference.openCall(wrappedExecutable, getDeclaredParameterTypes(executable), dependsOnTarget(executable) ? targetType : null, typeArguments)
			: new CallTypes(getParameterTypes(executable, targetType), getReturnType(executable, targetType));
	}

	/**
	 * Retains the executables to which explicit type arguments can be passed. Like in Java, they are ignored if an executable has
	 * no type parameters (JLS 15.12.2.1).
	 */
	static void retainForTypeArguments(Context ctx, Node nameNode, List<GeneralizedExecutable> executables, List<JavaType> typeArguments) {
		if (typeArguments.isEmpty() || executables.isEmpty()) {
			return;
		}
		List<GeneralizedExecutable> matchingExecutables = executables.stream()
			.filter(executable -> {
				int numTypeParameters = executable.getWrappedExecutable().getTypeParameters().length;
				return numTypeParameters == 0 || numTypeParameters == typeArguments.size();
			})
			.collect(Collectors.toList());
		if (matchingExecutables.isEmpty()) {
			throw ctx.error(nameNode, "Wrong number of type arguments. Possible candidates are: " + formatAll(executables));
		}
		executables.retainAll(matchingExecutables);
	}

	static boolean isGeneric(@Nullable Executable executable, @Nullable JavaType targetType) {
		return executable != null
			&& (executable.getTypeParameters().length > 0 || executable instanceof Constructor && targetType != null && TypeInference.isOpen(targetType));
	}

	private static <T> List<T> getExpectedArgumentTypes(GeneralizedExecutable executable, int argIndex, List<T> parameterTypes, Function<T, T> componentTypeGetter) {
		int lastIndex = parameterTypes.size() - 1;
		if (!executable.isVarArgs()) {
			return argIndex <= lastIndex ? Collections.singletonList(parameterTypes.get(argIndex)) : Collections.emptyList();
		}
		List<T> argumentTypes = new ArrayList<>(2);
		if (argIndex <= lastIndex) {
			argumentTypes.add(parameterTypes.get(argIndex));
		}
		if (argIndex >= lastIndex) {
			argumentTypes.add(componentTypeGetter.apply(parameterTypes.get(lastIndex)));
		}
		return argumentTypes;
	}

	/**
	 * Returns the types of the parameters with their type arguments
	 *
	 * @param targetType	the type an instance method is called on or a constructor creates. It is ignored for static methods
	 *						and methods of the script.
	 */
	private static List<JavaType> getParameterTypes(GeneralizedExecutable executable, @Nullable JavaType targetType) {
		if (executable instanceof ScriptMethod) {
			return ((ScriptMethod) executable).getGenericParameterTypes();
		}
		return Arrays.stream(getDeclaredParameterTypes(executable)).map(type -> getMemberType(executable, type, targetType)).collect(Collectors.toList());
	}

	private static Type[] getDeclaredParameterTypes(GeneralizedExecutable executable) {
		Executable wrappedExecutable = executable.getWrappedExecutable();
		Class<?>[] parameterClasses = executable.getParameterTypes();
		Type[] genericTypes = wrappedExecutable == null ? parameterClasses : wrappedExecutable.getGenericParameterTypes();
		// the generic types of some constructors lack the parameters that the compiler has added
		return genericTypes.length == parameterClasses.length ? genericTypes : parameterClasses;
	}

	/**
	 * Returns the return type with its type arguments
	 *
	 * @param targetType	see {@link #getParameterTypes}
	 */
	static JavaType getReturnType(GeneralizedExecutable executable, @Nullable JavaType targetType) {
		if (executable instanceof ScriptMethod) {
			return ((ScriptMethod) executable).getGenericReturnType();
		}
		Executable wrappedExecutable = executable.getWrappedExecutable();
		if (wrappedExecutable instanceof Method) {
			return getMemberType(executable, ((Method) wrappedExecutable).getGenericReturnType(), targetType);
		}
		return targetType != null ? targetType : JavaTypes.withUnknownArguments(executable.getReturnType());
	}

	private static JavaType getMemberType(GeneralizedExecutable executable, Type type, @Nullable JavaType targetType) {
		return dependsOnTarget(executable) && targetType != null
			? GenericTypes.getMemberType(targetType, executable.getWrappedExecutable().getDeclaringClass(), type)
			: JavaTypes.of(type);
	}

	private static boolean dependsOnTarget(GeneralizedExecutable executable) {
		return executable.isInstanceMethod() || executable.getWrappedExecutable() instanceof Constructor;
	}

	/**
	 * Returns whether an argument of type {@code argumentType} (null for the null type) can be passed as
	 * argument {@code argIndex}
	 */
	static boolean acceptsArgument(GeneralizedExecutable executable, int argIndex, @Nullable Class<?> argumentType) {
		return getExpectedArgumentTypes(executable, argIndex).stream()
			.anyMatch(expectedType -> Conversions.isConvertible(argumentType, expectedType));
	}

	static boolean acceptsNumberOfArguments(GeneralizedExecutable executable, int numArguments) {
		int numParameters = executable.getParameterTypes().length;
		return executable.isVarArgs() ? numArguments >= numParameters - 1 : numArguments == numParameters;
	}

	static List<GeneralizedExecutable> getBestMatchingExecutables(List<GeneralizedExecutable> executables, Class<?>[] argumentTypes) {
		OverloadResolver<GeneralizedExecutable> overloadResolver = new OverloadResolver<>(argumentTypes);
		for (GeneralizedExecutable executable : executables) {
			Class<?>[] parameterTypes = executable.getParameterTypes();
			if (executable.isVarArgs()) {
				overloadResolver.registerVariadicOverload(executable, parameterTypes);
			} else {
				overloadResolver.registerRegularOverload(executable, parameterTypes);
			}
		}
		return overloadResolver.getBestMatchingOverloads();
	}

	/**
	 * Converts the arguments to the types of the parameters and collects those of a variadic parameter in an array
	 *
	 * @param argumentTypes	the types of the arguments ({@code null} for the null type). They, not the values, determine
	 *						whether a single variadic argument is the array itself or an element of it.
	 */
	static Object[] createArgumentArray(GeneralizedExecutable executable, List<Object> argumentValues, List<Class<?>> argumentTypes) {
		Class<?>[] parameterTypes = executable.getParameterTypes();
		int numParameters = parameterTypes.length;
		int numArguments = argumentValues.size();
		if (!executable.isVarArgs()) {
			if (numArguments != numParameters) {
				throw new IllegalArgumentException("Expected " + numParameters + " arguments, but number is " + numArguments);
			}
			Object[] arguments = new Object[numParameters];
			for (int i = 0; i < numParameters; i++) {
				arguments[i] = Conversions.convert(argumentValues.get(i), parameterTypes[i]);
			}
			return arguments;
		}

		if (numArguments < numParameters - 1) {
			throw new IllegalArgumentException("Expected at least " + (numParameters - 1) + " arguments, but number is " + numArguments);
		}
		Object[] arguments = new Object[numParameters];
		int variadicArgumentIndex = numParameters - 1;
		for (int i = 0; i < variadicArgumentIndex; i++) {
			arguments[i] = Conversions.convert(argumentValues.get(i), parameterTypes[i]);
		}
		Class<?> varArgClass = parameterTypes[variadicArgumentIndex];
		Class<?> varArgComponentClass = varArgClass.getComponentType();
		if (numArguments == numParameters) {
			Object variadicArgument = argumentValues.get(variadicArgumentIndex);
			Class<?> argumentType = argumentTypes.get(variadicArgumentIndex);
			// if the type fits neither (possible for the parameters of a method reference), then the value decides
			boolean isArray = Conversions.isConvertible(argumentType, varArgClass)
				|| !Conversions.isConvertible(argumentType, varArgComponentClass) && (variadicArgument == null || varArgClass.isInstance(variadicArgument));
			if (isArray) {
				arguments[variadicArgumentIndex] = Conversions.convert(variadicArgument, varArgClass);
				return arguments;
			}
		}
		int numVarArgs = numArguments - numParameters + 1;
		Object varArgArray = Array.newInstance(varArgComponentClass, numVarArgs);
		for (int i = 0; i < numVarArgs; i++) {
			Array.set(varArgArray, i, Conversions.convert(argumentValues.get(variadicArgumentIndex + i), varArgComponentClass));
		}
		arguments[variadicArgumentIndex] = varArgArray;
		return arguments;
	}

	/**
	 * Calls a method or constructor after informing the access listeners. This is the only place where scripts call Java
	 * code. Throws the exceptions of the called code.
	 *
	 * @param callNode	the whole call, {@code nameNode} is the part of it that names the executable
	 */
	static Object call(Context ctx, Node callNode, Node nameNode, GeneralizedExecutable executable, @Nullable Object instance, Object[] arguments) throws Throwable {
		Executable wrappedExecutable = executable.getWrappedExecutable();
		ctx.beforeAccess(nameNode, callNode, wrappedExecutable, AccessKind.CALL, instance, arguments);
		try {
			return invoke(wrappedExecutable, instance, arguments);
		} catch (InvocationTargetException e) {
			throw e.getCause();
		} catch (IllegalAccessException | AccessDeniedException e) {
			throw ctx.error(nameNode, "Cannot access " + executable + ": " + e.getMessage(), e);
		} finally {
			// replaces a result or exception
			ctx.guard.checkTimeout(ctx.run.text, nameNode);
		}
	}

	private static Object invoke(Executable executable, @Nullable Object instance, Object[] arguments) throws InvocationTargetException, IllegalAccessException, InstantiationException, AccessDeniedException {
		Executable accessibleExecutable = makeAccessible(executable);
		try {
			return accessibleExecutable instanceof Method
				? ((Method) accessibleExecutable).invoke(instance, arguments)
				: ((Constructor<?>) accessibleExecutable).newInstance(arguments);
		} catch (InvocationTargetException e) {
			Throwable cause = e.getCause();
			// a lambda of the script may throw any checked exception, which its proxy wraps
			throw cause instanceof UndeclaredThrowableException && cause.getCause() != null ? new InvocationTargetException(cause.getCause()) : e;
		}
	}

	private static Executable makeAccessible(Executable executable) throws AccessDeniedException {
		try {
			executable.setAccessible(true);
			return executable;
		} catch (Exception e) {
			if (executable instanceof Method) {
				/*
				 * The method may be inaccessible because its class is inaccessible (e.g. ReferencePipeline$Head
				 * in Java 17), but it may override an accessible method of a base class (e.g. Stream.filter()).
				 */
				for (Method baseMethod : ReflectionUtils.getBaseMethods((Method) executable)) {
					try {
						baseMethod.setAccessible(true);
						return baseMethod;
					} catch (Exception ignored) {
						/* try next base method */
					}
				}
			}
			throw new AccessDeniedException("Access to executable " + executable.getName() + "() has been denied: " + e, e);
		}
	}

	static String formatAll(Collection<GeneralizedExecutable> executables) {
		return executables.stream().map(GeneralizedExecutable::toString).collect(Collectors.joining(", "));
	}
}
