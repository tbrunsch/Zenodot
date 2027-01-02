package dd.kms.zenodot.v2.java.common;
import dd.kms.zenodot.v2.java.types.GenericTypes;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;

import java.lang.reflect.*;
import java.util.*;
import java.util.stream.Collectors;

public class ReflectionUtils
{
	/**
	 * Returns a common super class or interface of two reference types. If there are several, then one of them is selected. Two
	 * interfaces have at least {@code Object} in common.
	 */
	public static Class<?> getCommonSuperClass(Class<?> class1, Class<?> class2) {
		Set<Class<?>> commonClasses = getSuperClassesAndInterfaces(class1);
		commonClasses.removeIf(clazz -> !clazz.isAssignableFrom(class2));
		Class<?> commonClass = getBestMatchingClass(class1, commonClasses);
		return commonClass == null ? Object.class : commonClass;
	}

	private static Set<Class<?>> getSuperClassesAndInterfaces(Class<?> clazz) {
		List<Class<?>> superClasses = new ArrayList<>();
		Set<Class<?>> superInterfaces = new LinkedHashSet<>();
		for (Class<?> superClass = clazz; superClass != null; superClass = superClass.getSuperclass()) {
			superClasses.add(superClass);
			addSuperInterfaces(superClass, superInterfaces);
		}
		Set<Class<?>> result = new LinkedHashSet<>();
		result.addAll(superClasses);
		result.addAll(superInterfaces);
		return result;
	}

	private static void addSuperInterfaces(Class<?> clazz, Set<Class<?>> superInterfaces) {
		for (Class<?> superInterface : clazz.getInterfaces()) {
			superInterfaces.add(superInterface);
			addSuperInterfaces(superInterface, superInterfaces);
		}
	}

	private static Class<?> getBestMatchingClass(Class<?> clazz, Iterable<Class<?>> candidateClasses) {
		Class<?> bestClass = null;
		for (Class<?> candidateClass : candidateClasses) {
			if (!candidateClass.isAssignableFrom(clazz)) {
				continue;
			}
			if (bestClass == null || bestClass.isAssignableFrom(candidateClass)) {
				bestClass = candidateClass;
			}
		}
		return bestClass;
	}

	public static boolean isFunctionalInterface(Class<?> clazz) {
		if (!clazz.isInterface()) {
			return false;
		}
		List<Method> unimplementedMethods = getUnimplementedMethods(clazz);
		return unimplementedMethods.size() == 1;
	}

	public static List<Method> getUnimplementedMethods(Class<?> clazz) {
		MethodScanner scanner = MethodScannerBuilder.create().staticMode(StaticMode.NON_STATIC).build();
		List<Method> methods = scanner.getMethods(clazz);
		return methods.stream()
			.filter(method -> !method.isDefault())
			.filter(method -> Modifier.isAbstract(method.getModifiers()))
			.filter(method -> !isToStringMethod(method))
			.filter(method -> !isEqualsMethod(method))
			.filter(method -> !isHashCodeMethod(method))
			.collect(Collectors.toList());
	}

	private static boolean isToStringMethod(Method method) {
		return method.getName().equals("toString")
			&& method.getParameterCount() == 0;
	}

	private static boolean isEqualsMethod(Method method) {
		return method.getName().equals("equals")
			&& method.getParameterCount() == 1
			&& method.getParameterTypes()[0] == Object.class;
	}

	private static boolean isHashCodeMethod(Method method) {
		return method.getName().equals("hashCode")
			&& method.getParameterCount() == 0;
	}

	/**
	 * Returns the methods that {@code method} overrides or implements
	 */
	public static Collection<Method> getBaseMethods(Method method) {
		return getBaseMethods(method, method.getDeclaringClass());
	}

	/**
	 * Returns the methods that {@code method} overrides or implements in {@code clazz}, its class or a subclass of it. A
	 * subclass can implement further interfaces with inherited methods.
	 */
	public static Collection<Method> getBaseMethods(Method method, Class<?> clazz) {
		Set<Method> baseMethods = new LinkedHashSet<>();
		addBaseMethods(method, clazz, clazz, baseMethods, new HashSet<>());
		return baseMethods;
	}

	private static void addBaseMethods(Method method, Class<?> clazz, Class<?> type, Set<Method> baseMethods, Set<Class<?>> visitedTypes) {
		if (!visitedTypes.add(type)) {
			return;
		}
		if (type != clazz && type != method.getDeclaringClass()) {
			for (Method declaredMethod : type.getDeclaredMethods()) {
				if (declaredMethod.getName().equals(method.getName()) && isOverriddenBy(declaredMethod, method, clazz)) {
					baseMethods.add(declaredMethod);
				}
			}
		}
		if (type.getSuperclass() != null) {
			addBaseMethods(method, clazz, type.getSuperclass(), baseMethods, visitedTypes);
		}
		for (Class<?> superInterface : type.getInterfaces()) {
			addBaseMethods(method, clazz, superInterface, baseMethods, visitedTypes);
		}
	}

	/**
	 * Returns the methods of {@code clazz} and its super classes that {@code method} may forward to if it is a bridge method, otherwise an empty
	 * list. The compiler generates such methods: {@code class Printer implements Consumer<String>} contains {@code accept(Object)}, which
	 * calls {@code accept(String)}.
	 *
	 * @param clazz	the declaring class of the method or a subclass, which can override the method that is called
	 */
	public static List<Method> getBridgedMethods(Method method, Class<?> clazz) {
		List<Method> bridgedMethods = new ArrayList<>();
		if (!method.isBridge()) {
			return bridgedMethods;
		}
		for (Class<?> c = clazz; c != null; c = c.getSuperclass()) {
			for (Method candidate : c.getDeclaredMethods()) {
				if (!candidate.isSynthetic() && isBridgeTo(method, candidate)) {
					bridgedMethods.add(candidate);
				}
			}
		}
		return bridgedMethods;
	}

	private static boolean isBridgeTo(Method bridge, Method method) {
		if (!bridge.getName().equals(method.getName())
			|| bridge.getParameterCount() != method.getParameterCount()
			|| !bridge.getReturnType().isAssignableFrom(method.getReturnType())) {
			return false;
		}
		Class<?>[] bridgeTypes = bridge.getParameterTypes();
		Class<?>[] types = method.getParameterTypes();
		for (int i = 0; i < types.length; i++) {
			if (!bridgeTypes[i].isAssignableFrom(types[i])) {
				return false;
			}
		}
		return true;
	}

	public static boolean isOverriddenBy(Executable baseExecutable, Executable potentialOverride) {
		return isOverriddenBy(baseExecutable, potentialOverride, potentialOverride.getDeclaringClass());
	}

	/**
	 * @param potentialSubClass	the class of {@code potentialOverride} or a subclass that inherits it
	 */
	private static boolean isOverriddenBy(Executable baseExecutable, Executable potentialOverride, Class<?> potentialSubClass) {
		Class<?> executableClass = baseExecutable.getClass();
		if (!Objects.equals(executableClass, potentialOverride.getClass())) {
			return false;
		}
		int baseModifiers = baseExecutable.getModifiers();
		if (Modifier.isStatic(baseModifiers)) {
			return false;
		}
		int potentialOverrideModifiers = potentialOverride.getModifiers();
		if (Modifier.isStatic(potentialOverrideModifiers)) {
			return false;
		}
		AccessModifier baseAccessModifier = AccessModifier.getValue(baseModifiers);
		AccessModifier potentialOverrideAccessModifier = AccessModifier.getValue(potentialOverrideModifiers);
		if (baseAccessModifier.compareTo(potentialOverrideAccessModifier) < 0) {
			return false;
		}

		if (baseExecutable.equals(potentialOverride)) {
			return true;
		}
		if (Objects.equals(executableClass, Constructor.class)) {
			return false;
		}
		if (potentialOverride instanceof Constructor) {
			return false;
		}

		if (baseExecutable.isSynthetic() && baseExecutable instanceof Method && !(((Method) baseExecutable).isBridge())) {
			return false;
		}
		if (potentialOverride.isSynthetic() && potentialOverride instanceof Method && !(((Method) potentialOverride).isBridge())) {
			return false;
		}

		/*
		 * We would like to check whether baseExecutable.isVarArgs() == potentialOverride.isVarArgs().
		 * However, for some reason, JimfsFileSystem.getPath() was considered var args in debug mode,
		 * but not in release mode. As a consequence, this method did not detect that this method
		 * overrides FileSystem.getPath(). As a workaround, we removed that check.
		 */

		if (!baseExecutable.getName().equals(potentialOverride.getName())) {
			return false;
		}

		Class<?> baseClass = baseExecutable.getDeclaringClass();
		if (Objects.equals(baseClass, potentialSubClass) || !baseClass.isAssignableFrom(potentialSubClass)) {
			return false;
		}

		final AccessModifier requiredBaseVisibility;
		if (isInnerClassOf(potentialSubClass, baseClass)) {
			requiredBaseVisibility = AccessModifier.PRIVATE;
		} else {
			Package basePackage = baseClass.getPackage();
			Package potentialSubClassPackage = potentialSubClass.getPackage();
			requiredBaseVisibility = Objects.equals(basePackage, potentialSubClassPackage)
				? AccessModifier.PACKAGE_PRIVATE
				: AccessModifier.PROTECTED;
		}
		if (requiredBaseVisibility.compareTo(baseAccessModifier) < 0) {
			return false;
		}

		return Arrays.equals(baseExecutable.getParameterTypes(), potentialOverride.getParameterTypes())
			|| Arrays.equals(getParameterTypes(baseExecutable, potentialSubClass), potentialOverride.getParameterTypes());
	}

	/**
	 * Returns the parameter types that the method of a super type has in {@code clazz}, e.g. {@code String} for
	 * {@code Consumer.accept(T)} in {@code class Printer implements Consumer<String>}
	 */
	private static Class<?>[] getParameterTypes(Executable baseExecutable, Class<?> clazz) {
		JavaType type = JavaTypes.withUnknownArguments(clazz);
		return Arrays.stream(baseExecutable.getGenericParameterTypes())
			.map(parameterType -> GenericTypes.getMemberType(type, baseExecutable.getDeclaringClass(), parameterType).toClass())
			.toArray(Class<?>[]::new);
	}

	private static boolean isInnerClassOf(Class<?> clazz, Class<?> potentialEnclosingClass) {
		while (clazz != null) {
			if (Objects.equals(clazz, potentialEnclosingClass)) {
				return true;
			}
			clazz = clazz.getEnclosingClass();
		}
		return false;
	}

	public static boolean tryMakeAccessible(AccessibleObject accessibleObject) {
		if (accessibleObject.isAccessible()) {
			return true;
		}
		try {
			accessibleObject.setAccessible(true);
			return true;
		} catch (Exception e) {
			return false;
		}
	}

	public static boolean tryMakeAccessible(GeneralizedField generalizedField) {
		if (generalizedField.isAccessible()) {
			return true;
		}
		try {
			generalizedField.setAccessible(true);
			return true;
		} catch (AccessDeniedException e) {
			return false;
		}
	}
}
