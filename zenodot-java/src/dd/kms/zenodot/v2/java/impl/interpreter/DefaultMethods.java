package dd.kms.zenodot.v2.java.impl.interpreter;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * Calls the default methods of an interface on a proxy. {@code Method.invoke()} would call the proxy again.
 */
final class DefaultMethods
{
	/**
	 * Returns the method that a call of {@code method} on an object of the class {@code interfaceClass} selects: an interface can
	 * override the methods of its super interfaces
	 */
	static Method getMostSpecificMethod(Class<?> interfaceClass, Method method) {
		try {
			return interfaceClass.getMethod(method.getName(), method.getParameterTypes());
		} catch (NoSuchMethodException e) {
			return method;
		}
	}

	static Object invoke(Object proxy, Method defaultMethod, Object[] arguments) throws Throwable {
		MethodHandle handle;
		try {
			handle = getHandle(defaultMethod);
		} catch (ReflectiveOperationException e) {
			throw new UnsupportedOperationException("Cannot call the default method " + defaultMethod + " of a Zenodot lambda or method reference", e);
		}
		return handle.bindTo(proxy).invokeWithArguments(arguments);
	}

	private static MethodHandle getHandle(Method defaultMethod) throws ReflectiveOperationException {
		Class<?> interfaceClass = defaultMethod.getDeclaringClass();
		MethodType type = MethodType.methodType(defaultMethod.getReturnType(), defaultMethod.getParameterTypes());
		try {
			// possible since Java 9 for all interfaces that are accessible here
			return MethodHandles.lookup().findSpecial(interfaceClass, defaultMethod.getName(), type, interfaceClass);
		} catch (IllegalAccessException e) {
			return getPrivateLookup(interfaceClass).findSpecial(interfaceClass, defaultMethod.getName(), type, interfaceClass);
		}
	}

	private static MethodHandles.Lookup getPrivateLookup(Class<?> clazz) throws ReflectiveOperationException {
		Method privateLookupIn;
		try {
			privateLookupIn = MethodHandles.class.getMethod("privateLookupIn", Class.class, MethodHandles.Lookup.class);
		} catch (NoSuchMethodException e) {
			// Java 8; with all modes, the interfaces of the JDK are rejected
			Constructor<MethodHandles.Lookup> constructor = MethodHandles.Lookup.class.getDeclaredConstructor(Class.class, int.class);
			constructor.setAccessible(true);
			return constructor.newInstance(clazz, MethodHandles.Lookup.PUBLIC | MethodHandles.Lookup.PRIVATE | MethodHandles.Lookup.PACKAGE);
		}
		return (MethodHandles.Lookup) privateLookupIn.invoke(null, clazz, MethodHandles.lookup());
	}

	private DefaultMethods() {}
}
