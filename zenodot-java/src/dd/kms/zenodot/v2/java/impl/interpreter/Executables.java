package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.common.AccessDeniedException;
import dd.kms.zenodot.v2.java.common.ReflectionUtils;
import dd.kms.zenodot.v2.java.impl.matching.MatchRatings;
import dd.kms.zenodot.v2.java.impl.overloadresolution.OverloadResolver;

import java.lang.reflect.*;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Reflection utilities for methods and constructors. Ported from the old {@code ExecutableInfo} classes.
 */
final class Executables
{
	static Class<?> getReturnType(Executable executable) {
		return executable instanceof Method ? ((Method) executable).getReturnType() : executable.getDeclaringClass();
	}

	static boolean isArgumentIndexValid(Executable executable, int argIndex) {
		return executable.isVarArgs() || argIndex < executable.getParameterCount();
	}

	/**
	 * Types an argument with index {@code argIndex} may have. For the variadic parameter of a variadic
	 * executable, these are the array type and its component type.
	 */
	static List<Class<?>> getExpectedArgumentTypes(Executable executable, int argIndex) {
		Class<?>[] parameterTypes = executable.getParameterTypes();
		int lastIndex = parameterTypes.length - 1;
		if (!executable.isVarArgs()) {
			return argIndex <= lastIndex ? Collections.singletonList(parameterTypes[argIndex]) : Collections.emptyList();
		}
		List<Class<?>> argumentTypes = new ArrayList<>(2);
		if (argIndex <= lastIndex) {
			argumentTypes.add(parameterTypes[argIndex]);
		}
		if (argIndex >= lastIndex) {
			argumentTypes.add(parameterTypes[lastIndex].getComponentType());
		}
		return argumentTypes;
	}

	/**
	 * Returns whether an argument of type {@code argumentType} (null for the null type) can be passed as
	 * argument {@code argIndex}
	 */
	static boolean acceptsArgument(Executable executable, int argIndex, @Nullable Class<?> argumentType) {
		return getExpectedArgumentTypes(executable, argIndex).stream()
			.anyMatch(expectedType -> MatchRatings.isConvertibleTo(argumentType, expectedType));
	}

	static boolean acceptsNumberOfArguments(Executable executable, int numArguments) {
		int numParameters = executable.getParameterCount();
		return executable.isVarArgs() ? numArguments >= numParameters - 1 : numArguments == numParameters;
	}

	static <T extends Executable> List<T> getBestMatchingExecutables(List<T> executables, Class<?>[] argumentTypes) {
		OverloadResolver<T> overloadResolver = new OverloadResolver<>(argumentTypes);
		for (T executable : executables) {
			Class<?>[] parameterTypes = executable.getParameterTypes();
			if (executable.isVarArgs()) {
				overloadResolver.registerVariadicOverload(executable, parameterTypes);
			} else {
				overloadResolver.registerRegularOverload(executable, parameterTypes);
			}
		}
		return overloadResolver.getBestMatchingOverloads();
	}

	static Object[] createArgumentArray(Executable executable, List<Object> argumentValues) {
		Class<?>[] parameterTypes = executable.getParameterTypes();
		int numParameters = parameterTypes.length;
		int numArguments = argumentValues.size();
		if (!executable.isVarArgs()) {
			if (numArguments != numParameters) {
				throw new IllegalArgumentException("Expected " + numParameters + " arguments, but number is " + numArguments);
			}
			Object[] arguments = new Object[numParameters];
			for (int i = 0; i < numParameters; i++) {
				arguments[i] = ReflectionUtils.convertTo(argumentValues.get(i), parameterTypes[i], false);
			}
			return arguments;
		}

		if (numArguments < numParameters - 1) {
			throw new IllegalArgumentException("Expected at least " + (numParameters - 1) + " arguments, but number is " + numArguments);
		}
		Object[] arguments = new Object[numParameters];
		int variadicArgumentIndex = numParameters - 1;
		for (int i = 0; i < variadicArgumentIndex; i++) {
			arguments[i] = ReflectionUtils.convertTo(argumentValues.get(i), parameterTypes[i], false);
		}
		Class<?> varArgClass = parameterTypes[variadicArgumentIndex];
		if (numArguments == numParameters) {
			// one variadic argument: it can be the array itself (preferred) or an element of it
			Object variadicArgument = argumentValues.get(variadicArgumentIndex);
			if (variadicArgument == null || varArgClass.isInstance(variadicArgument)) {
				arguments[variadicArgumentIndex] = variadicArgument;
				return arguments;
			}
		}
		int numVarArgs = numArguments - numParameters + 1;
		Class<?> varArgComponentClass = varArgClass.getComponentType();
		Object varArgArray = Array.newInstance(varArgComponentClass, numVarArgs);
		for (int i = 0; i < numVarArgs; i++) {
			Array.set(varArgArray, i, ReflectionUtils.convertTo(argumentValues.get(variadicArgumentIndex + i), varArgComponentClass, false));
		}
		arguments[variadicArgumentIndex] = varArgArray;
		return arguments;
	}

	/**
	 * Invokes a method or constructor. Exceptions thrown by the invoked code are thrown as
	 * {@link InvocationTargetException}.
	 */
	static Object invoke(Executable executable, @Nullable Object instance, Object[] arguments) throws InvocationTargetException, IllegalAccessException, InstantiationException, AccessDeniedException {
		Executable accessibleExecutable = makeAccessible(executable);
		return accessibleExecutable instanceof Method
			? ((Method) accessibleExecutable).invoke(instance, arguments)
			: ((Constructor<?>) accessibleExecutable).newInstance(arguments);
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

	static String format(Executable executable) {
		Class<?>[] parameterTypes = executable.getParameterTypes();
		List<String> parameterTypeNames = new ArrayList<>(parameterTypes.length);
		for (int i = 0; i < parameterTypes.length; i++) {
			boolean isVariadicParameter = executable.isVarArgs() && i == parameterTypes.length - 1;
			parameterTypeNames.add(isVariadicParameter
				? parameterTypes[i].getComponentType().getSimpleName() + "..."
				: parameterTypes[i].getSimpleName());
		}
		String name = executable instanceof Constructor ? executable.getDeclaringClass().getSimpleName() : executable.getName();
		return name + "(" + String.join(", ", parameterTypeNames) + ")";
	}

	static String formatAll(Collection<? extends Executable> executables) {
		return executables.stream().map(Executables::format).collect(Collectors.joining(", "));
	}
}
