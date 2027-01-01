package dd.kms.zenodot.v2.tagfiles;

import dd.kms.zenodot.v2.java.api.tags.ClassMembers;
import dd.kms.zenodot.v2.java.syntax.nodes.SynchronizedNode;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the Java constructs that the entries of a {@link JavaTagFile} describe
 */
final class ConstructParser
{
	private static final String			NAME			= "[\\p{javaJavaIdentifierStart}][\\p{javaJavaIdentifierPart}]*";
	private static final String			CLASS_NAME		= NAME + "(?:\\." + NAME + ")*";
	private static final String			TYPE			= CLASS_NAME + "(?:\\[\\])*(?:\\.\\.\\.)?";
	private static final Pattern		CONSTRUCT		= Pattern.compile("(?<class>" + CLASS_NAME + ")(?:#(?:(?<all>\\*)|(?<name>" + NAME + ")(?:\\((?<parameters>\\*|" + TYPE + "(?:," + TYPE + ")*)?\\))?))?");
	private static final String			CONSTRUCTOR		= "new";

	/**
	 * A keyword, so it cannot be the name of a class
	 */
	private static final String			SYNCHRONIZED	= "synchronized";

	private static final List<Class<?>>	PRIMITIVE_TYPES	= Arrays.asList(boolean.class, char.class, byte.class, short.class, int.class, long.class, float.class, double.class);

	/**
	 * @param text	a construct without whitespace
	 */
	static Object parse(String text) throws InvalidConstructException, UnknownConstructException {
		if (SYNCHRONIZED.equals(text)) {
			return SynchronizedNode.class;
		}
		Matcher matcher = CONSTRUCT.matcher(text);
		if (!matcher.matches()) {
			throw new InvalidConstructException("'" + text + "' is no construct. "
				+ (text.contains("<") ? "Write types without type arguments." : "Expected 'package.Class', 'package.Class#field', 'package.Class#method(package.Type, int)', 'package.Class#method(*)' or 'package.Class#*'."));
		}
		String name = matcher.group("name");
		String parameters = matcher.group("parameters");
		boolean isExecutable = text.endsWith(")");
		if (CONSTRUCTOR.equals(name) && !isExecutable) {
			throw new InvalidConstructException("Expected '(' after '" + text + "'");
		}
		Class<?> clazz = findClass(matcher.group("class"));
		try {
			return findMembers(clazz, matcher.group("all") != null, name, parameters, isExecutable);
		} catch (LinkageError e) {
			throw new UnknownConstructException("The members of class '" + clazz.getName() + "' cannot be read: " + e);
		}
	}

	private static Object findMembers(Class<?> clazz, boolean all, String name, String parameters, boolean isExecutable) throws UnknownConstructException {
		if (all) {
			return ClassMembers.all(clazz);
		}
		if (name == null) {
			return clazz;
		}
		if (!isExecutable) {
			return ClassMembers.member(clazz, findField(clazz, name));
		}
		if ("*".equals(parameters)) {
			return findAll(clazz, name);
		}
		String[] typeNames = parameters == null ? new String[0] : parameters.split(",");
		Class<?>[] parameterTypes = new Class<?>[typeNames.length];
		for (int i = 0; i < typeNames.length; i++) {
			parameterTypes[i] = findType(typeNames[i]);
		}
		String signature = name + "(" + (parameters == null ? "" : parameters.replace(",", ", ")) + ")";
		return ClassMembers.member(clazz, name.equals(CONSTRUCTOR) ? findConstructor(clazz, parameterTypes, signature) : findMethod(clazz, name, parameterTypes, signature));
	}

	/*
	 * Classes
	 */
	private static Class<?> findType(String name) throws UnknownConstructException {
		String componentName = name.replace("...", "[]");
		int dimensions = 0;
		while (componentName.endsWith("[]")) {
			componentName = componentName.substring(0, componentName.length() - 2);
			dimensions++;
		}
		Class<?> type = null;
		for (Class<?> primitiveType : PRIMITIVE_TYPES) {
			if (primitiveType.getName().equals(componentName)) {
				type = primitiveType;
			}
		}
		if (type == null) {
			type = findClass(componentName);
		}
		for (int i = 0; i < dimensions; i++) {
			type = Array.newInstance(type, 0).getClass();
		}
		return type;
	}

	/**
	 * Uses the class loader of Zenodot, because scripts do so as well. {@code a.b.C.D} can also be the member class {@code D} of
	 * {@code a.b.C}.
	 */
	private static Class<?> findClass(String name) throws UnknownConstructException {
		String className = name;
		while (true) {
			try {
				return Class.forName(className, false, ClassMembers.class.getClassLoader());
			} catch (ClassNotFoundException | LinkageError e) {
				int lastDot = className.lastIndexOf('.');
				if (lastDot < 0) {
					throw new UnknownConstructException("Unknown class '" + name + "'" + (name.contains(".") ? "" : ". The name must contain the package."));
				}
				className = className.substring(0, lastDot) + "$" + className.substring(lastDot + 1);
			}
		}
	}

	/*
	 * Members
	 */
	private static Field findField(Class<?> clazz, String name) throws UnknownConstructException {
		for (Class<?> c : getClassAndSuperTypes(clazz)) {
			for (Field field : c.getDeclaredFields()) {
				if (field.getName().equals(name)) {
					checkIsNotInheritedStatic(clazz, field);
					return field;
				}
			}
		}
		throw new UnknownConstructException("Class '" + clazz.getName() + "' has no field '" + name + "'. Methods are followed by '('.");
	}

	private static Constructor<?> findConstructor(Class<?> clazz, Class<?>[] parameterTypes, String signature) throws UnknownConstructException {
		try {
			return clazz.getDeclaredConstructor(parameterTypes);
		} catch (NoSuchMethodException e) {
			throw new UnknownConstructException("Class '" + clazz.getName() + "' has no constructor '" + signature + "'");
		}
	}

	private static Method findMethod(Class<?> clazz, String name, Class<?>[] parameterTypes, String signature) throws UnknownConstructException {
		for (Class<?> c : getClassAndSuperTypes(clazz)) {
			for (Method method : c.getDeclaredMethods()) {
				if (isInherited(clazz, method) && method.getName().equals(name) && Arrays.equals(method.getParameterTypes(), parameterTypes)) {
					checkIsNotInheritedStatic(clazz, method);
					return method;
				}
			}
		}
		throw new UnknownConstructException("Class '" + clazz.getName() + "' has no method '" + signature + "'");
	}

	private static ClassMembers findAll(Class<?> clazz, String name) throws UnknownConstructException {
		if (name.equals(CONSTRUCTOR)) {
			if (clazz.getDeclaredConstructors().length == 0) {
				throw new UnknownConstructException("Class '" + clazz.getName() + "' has no constructor");
			}
			return ClassMembers.constructors(clazz);
		}
		Method inheritedStaticMethod = null;
		for (Class<?> c : getClassAndSuperTypes(clazz)) {
			for (Method method : c.getDeclaredMethods()) {
				if (isInherited(clazz, method) && method.getName().equals(name)) {
					if (c == clazz || !Modifier.isStatic(method.getModifiers())) {
						return ClassMembers.methods(clazz, name);
					}
					inheritedStaticMethod = method;
				}
			}
		}
		if (inheritedStaticMethod != null) {
			checkIsNotInheritedStatic(clazz, inheritedStaticMethod);
		}
		throw new UnknownConstructException("Class '" + clazz.getName() + "' has no method '" + name + "'");
	}

	/**
	 * Methods the compiler generates have another version that is written in the code. Static methods of interfaces are not inherited.
	 */
	private static boolean isInherited(Class<?> clazz, Method method) {
		return !method.isSynthetic() && (method.getDeclaringClass() == clazz || !method.getDeclaringClass().isInterface() || !Modifier.isStatic(method.getModifiers()));
	}

	/**
	 * Zenodot reports a static member without the class that the script names, so an entry for a subclass would never match
	 */
	private static void checkIsNotInheritedStatic(Class<?> clazz, Member member) throws UnknownConstructException {
		if (Modifier.isStatic(member.getModifiers()) && member.getDeclaringClass() != clazz) {
			throw new UnknownConstructException("'" + member.getName() + "' is static, so the entry must name the class that declares it: '" + member.getDeclaringClass().getName() + "'");
		}
	}

	/**
	 * The class, its super classes from bottom to top, and then the interfaces. Interfaces have the methods of {@code Object}, too.
	 */
	private static Set<Class<?>> getClassAndSuperTypes(Class<?> clazz) {
		Set<Class<?>> classes = new LinkedHashSet<>();
		for (Class<?> c = clazz; c != null; c = c.getSuperclass()) {
			classes.add(c);
		}
		Deque<Class<?>> classesToProcess = new ArrayDeque<>(classes);
		while (!classesToProcess.isEmpty()) {
			for (Class<?> superInterface : classesToProcess.removeFirst().getInterfaces()) {
				if (classes.add(superInterface)) {
					classesToProcess.add(superInterface);
				}
			}
		}
		classes.add(Object.class);
		return classes;
	}

	/**
	 * The text is wrong, no matter which classes exist
	 */
	static final class InvalidConstructException extends Exception
	{
		InvalidConstructException(String message) {
			super(message);
		}
	}

	/**
	 * The class or member does not exist
	 */
	static final class UnknownConstructException extends Exception
	{
		UnknownConstructException(String message) {
			super(message);
		}
	}
}
