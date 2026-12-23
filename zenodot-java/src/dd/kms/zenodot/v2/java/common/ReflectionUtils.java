package dd.kms.zenodot.v2.java.common;

import java.lang.reflect.*;
import java.util.*;
import java.util.stream.Collectors;

public class ReflectionUtils
{
	public static Class<?> getCommonSuperClass(Class<?> class1, Class<?> class2) {
		Set<Class<?>> commonClasses = getSuperClassesAndInterfaces(class1);
		commonClasses.removeIf(clazz -> !clazz.isAssignableFrom(class2));
		return getBestMatchingClass(class1, commonClasses);
	}

	private static Set<Class<?>> getSuperClassesAndInterfaces(Class<?> clazz) {
		List<Class<?>> superClasses = new ArrayList<>();
		Set<Class<?>> superInterfaces = new LinkedHashSet<>();
		for (Class<?> superClass = clazz; superClass != null; superClass = superClass.getSuperclass()) {
			superClasses.add(superClass);
			superInterfaces.addAll(Arrays.asList(superClass.getInterfaces()));
		}
		Set<Class<?>> result = new LinkedHashSet<>();
		result.addAll(superClasses);
		result.addAll(superInterfaces);
		return result;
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

	public static Collection<Method> getBaseMethods(Method method) {
		Set<Method> baseMethods = new LinkedHashSet<>();
		addBaseMethods(method, baseMethods);
		return baseMethods;
	}

	private static void addBaseMethods(Method method, Set<Method> baseMethods) {
		Class<?> declaringClass = method.getDeclaringClass();
		Class<?> superClass = declaringClass.getSuperclass();
		if (superClass != null) {
			addBaseMethods(method, superClass, baseMethods);
		}
		Class<?>[] interfaces = declaringClass.getInterfaces();
		for (Class<?> implementedInterface : interfaces) {
			addBaseMethods(method, implementedInterface, baseMethods);
		}
	}

	private static void addBaseMethods(Method method, Class<?> superType, Set<Method> baseMethods) {
		String methodName = method.getName();
		Method[] declaredMethods = superType.getDeclaredMethods();
		for (Method declaredMethod : declaredMethods) {
			if (!Objects.equals(declaredMethod.getName(), methodName)) {
				continue;
			}
			if (isOverriddenBy(declaredMethod, method)) {
				if (baseMethods.add(declaredMethod)) {
					addBaseMethods(declaredMethod, baseMethods);
				}
			}
		}
	}

	public static boolean isOverriddenBy(Executable baseExecutable, Executable potentialOverride) {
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
		Class<?> potentialSubClass = potentialOverride.getDeclaringClass();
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

		Class<?>[] baseMethodParameters = baseExecutable.getParameterTypes();
		Class<?>[] potentialOverrideParameters = potentialOverride.getParameterTypes();
		return Arrays.equals(baseMethodParameters, potentialOverrideParameters);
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
