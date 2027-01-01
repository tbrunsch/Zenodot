package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.api.tags.PackagePattern;
import dd.kms.zenodot.v2.java.api.tags.PackageRef;
import dd.kms.zenodot.v2.java.common.ReflectionUtils;

import java.lang.reflect.Constructor;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The packages somebody has looked at. An access belongs to an unknown package as follows:
 * <ul>
 *     <li><b>Methods:</b> neither the method nor one it overrides is declared in a known package. So the result does not depend on whether the
 *     static or the runtime type of the object is known: {@code list.size()} is {@code List.size()} or the method of a class that implements {@code List}.</li>
 *     <li><b>Fields, static methods and classes:</b> the package of the class is not known.</li>
 *     <li><b>Constructors:</b> never, because creating an object is also an access to its class. Otherwise, the user would be asked twice.</li>
 * </ul>
 */
final class KnownPackages
{
	private final Set<PackagePattern>	patterns		= new LinkedHashSet<>();

	/**
	 * There can be many patterns, but the packages of loaded classes are limited
	 */
	private final Map<String, Boolean>	knownByPackage	= new ConcurrentHashMap<>();

	void add(PackagePattern pattern) {
		patterns.add(pattern);
	}

	/**
	 * Returns the package of {@code construct} if the access to it is an access to an unknown package, else {@code null}
	 */
	@Nullable
	PackageRef findUnknownPackage(Object construct) {
		if (construct instanceof Class) {
			return findUnknownPackage((Class<?>) construct);
		}
		if (!(construct instanceof Member) || construct instanceof Constructor) {
			return null;
		}
		PackageRef unknownPackage = findUnknownPackage(((Member) construct).getDeclaringClass());
		return unknownPackage != null && construct instanceof Method && overridesKnownMethod((Method) construct) ? null : unknownPackage;
	}

	@Nullable
	private PackageRef findUnknownPackage(Class<?> clazz) {
		Class<?> type = clazz;
		while (type.isArray()) {
			type = type.getComponentType();
		}
		if (type.isPrimitive()) {
			return null;
		}
		// Class.getPackage() can be null
		String className = type.getName();
		String packageName = className.substring(0, Math.max(className.lastIndexOf('.'), 0));
		boolean isKnown = knownByPackage.computeIfAbsent(packageName, name -> patterns.stream().anyMatch(pattern -> pattern.matches(name)));
		return isKnown ? null : new PackageRef(packageName);
	}

	private boolean overridesKnownMethod(Method method) {
		if (Modifier.isStatic(method.getModifiers())) {
			return false;
		}
		for (Method baseMethod : ReflectionUtils.getBaseMethods(method)) {
			if (findUnknownPackage(baseMethod.getDeclaringClass()) == null) {
				return true;
			}
		}
		// an interface can declare the public methods of Object again, but does not extend Object
		return method.getDeclaringClass().isInterface() && isMethodOfObject(method) && findUnknownPackage(Object.class) == null;
	}

	private static boolean isMethodOfObject(Method method) {
		try {
			Object.class.getMethod(method.getName(), method.getParameterTypes());
			return true;
		} catch (NoSuchMethodException e) {
			return false;
		}
	}
}
