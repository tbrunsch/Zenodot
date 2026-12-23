package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.common.AccessDeniedException;
import dd.kms.zenodot.v2.java.common.GeneralizedExecutable;
import dd.kms.zenodot.v2.java.common.ReflectionUtils;
import dd.kms.zenodot.v2.java.impl.matching.MatchRatings;
import dd.kms.zenodot.v2.java.impl.overloadresolution.OverloadResolver;
import dd.kms.zenodot.v2.java.types.GenericTypes;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;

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
	 *
	 * @param targetType	see {@link #getParameterTypes}
	 */
	static List<JavaType> getExpectedArgumentTypes(GeneralizedExecutable executable, int argIndex, @Nullable JavaType targetType) {
		return getExpectedArgumentTypes(executable, argIndex, getParameterTypes(executable, targetType), JavaType::getComponentType);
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
		Executable wrappedExecutable = executable.getWrappedExecutable();
		Class<?>[] parameterClasses = executable.getParameterTypes();
		Type[] genericTypes = wrappedExecutable == null ? parameterClasses : wrappedExecutable.getGenericParameterTypes();
		// the generic types of some constructors lack the parameters that the compiler has added
		Type[] types = genericTypes.length == parameterClasses.length ? genericTypes : parameterClasses;
		return Arrays.stream(types).map(type -> getMemberType(executable, type, targetType)).collect(Collectors.toList());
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
		Executable wrappedExecutable = executable.getWrappedExecutable();
		boolean dependsOnTarget = executable.isInstanceMethod() || wrappedExecutable instanceof Constructor;
		return dependsOnTarget && targetType != null
			? GenericTypes.getMemberType(targetType, wrappedExecutable.getDeclaringClass(), type)
			: JavaTypes.of(type);
	}

	/**
	 * Returns whether an argument of type {@code argumentType} (null for the null type) can be passed as
	 * argument {@code argIndex}
	 */
	static boolean acceptsArgument(GeneralizedExecutable executable, int argIndex, @Nullable Class<?> argumentType) {
		return getExpectedArgumentTypes(executable, argIndex).stream()
			.anyMatch(expectedType -> MatchRatings.isConvertibleTo(argumentType, expectedType));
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

	static Object[] createArgumentArray(GeneralizedExecutable executable, List<Object> argumentValues) {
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

	static String formatAll(Collection<GeneralizedExecutable> executables) {
		return executables.stream().map(GeneralizedExecutable::toString).collect(Collectors.joining(", "));
	}
}
