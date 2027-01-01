package dd.kms.zenodot.v2.tagfiles;

import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.java.api.tags.ClassMembers;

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
	private static final Pattern		CLASS			= Pattern.compile(CLASS_NAME);
	private static final String			TYPE			= CLASS_NAME + "(?:\\[\\])*(?:\\.\\.\\.)?";
	private static final String			PARAMETERS		= "\\((?<parameters>\\*|" + TYPE + "(?:," + TYPE + ")*)?\\)";
	private static final Pattern		METHOD			= Pattern.compile("(?<class>" + CLASS_NAME + ")#(?<name>" + NAME + ")" + PARAMETERS);
	private static final Pattern		CONSTRUCTOR		= Pattern.compile("(?<class>" + CLASS_NAME + ")" + PARAMETERS);
	private static final Pattern		FIELD			= Pattern.compile("(?<class>" + CLASS_NAME + ")#(?<name>" + NAME + ")");

	private static final List<Class<?>>	PRIMITIVE_TYPES	= Arrays.asList(boolean.class, char.class, byte.class, short.class, int.class, long.class, float.class, double.class);

	/*
	 * The texts contain no whitespace
	 */
	static Object parseMethod(String text) throws InvalidConstructException, UnknownConstructException {
		Matcher matcher = match(METHOD, text, "package.Class#method(package.Type, int)' or 'package.Class#method(*)");
		String name = matcher.group("name");
		return findMembers(findClass(matcher.group("class")), clazz -> isAll(matcher)
			? findAllMethods(clazz, name)
			: ClassMembers.member(clazz, findMethod(clazz, name, findParameterTypes(matcher), name + getSignature(matcher))));
	}

	static Object parseConstructor(String text) throws InvalidConstructException, UnknownConstructException {
		Matcher matcher = match(CONSTRUCTOR, text, "package.Class(package.Type, int)' or 'package.Class(*)");
		return findMembers(findClass(matcher.group("class")), clazz -> isAll(matcher)
			? findAllConstructors(clazz)
			: ClassMembers.member(clazz, findConstructor(clazz, findParameterTypes(matcher), getSignature(matcher))));
	}

	static Object parseField(String text) throws InvalidConstructException, UnknownConstructException {
		Matcher matcher = match(FIELD, text, "package.Class#field");
		return findMembers(findClass(matcher.group("class")), clazz -> ClassMembers.member(clazz, findField(clazz, matcher.group("name"))));
	}

	static Object parseMembersOf(String text) throws InvalidConstructException, UnknownConstructException {
		return ClassMembers.all(parseClass(text));
	}

	static Class<?> parseClass(String text) throws InvalidConstructException, UnknownConstructException {
		match(CLASS, text, "package.Class");
		return findClass(text);
	}

	static Object parseNodeClass(String text) throws InvalidConstructException, UnknownConstructException {
		Class<?> clazz = parseClass(text);
		if (!Node.class.isAssignableFrom(clazz)) {
			throw new UnknownConstructException("Class '" + clazz.getName() + "' is no class of a syntax node, because it does not implement '" + Node.class.getName() + "'");
		}
		return clazz;
	}

	private static Matcher match(Pattern pattern, String text, String expectedForms) throws InvalidConstructException {
		Matcher matcher = pattern.matcher(text);
		if (!matcher.matches()) {
			throw new InvalidConstructException("'" + text + "' is not correct. " + (text.contains("<") ? "Write types without type arguments." : "Expected '" + expectedForms + "'."));
		}
		return matcher;
	}

	private static Object findMembers(Class<?> clazz, MemberFinder finder) throws UnknownConstructException {
		try {
			return finder.find(clazz);
		} catch (LinkageError e) {
			throw new UnknownConstructException("The members of class '" + clazz.getName() + "' cannot be read: " + e);
		}
	}

	@FunctionalInterface
	private interface MemberFinder
	{
		Object find(Class<?> clazz) throws UnknownConstructException;
	}

	/*
	 * Parameters
	 */
	private static boolean isAll(Matcher matcher) {
		return "*".equals(matcher.group("parameters"));
	}

	private static String getSignature(Matcher matcher) {
		String parameters = matcher.group("parameters");
		return "(" + (parameters == null ? "" : parameters.replace(",", ", ")) + ")";
	}

	private static Class<?>[] findParameterTypes(Matcher matcher) throws UnknownConstructException {
		String parameters = matcher.group("parameters");
		String[] typeNames = parameters == null ? new String[0] : parameters.split(",");
		Class<?>[] parameterTypes = new Class<?>[typeNames.length];
		for (int i = 0; i < typeNames.length; i++) {
			parameterTypes[i] = findType(typeNames[i]);
		}
		return parameterTypes;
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

	private static ClassMembers findAllConstructors(Class<?> clazz) throws UnknownConstructException {
		if (clazz.getDeclaredConstructors().length == 0) {
			throw new UnknownConstructException("Class '" + clazz.getName() + "' has no constructor");
		}
		return ClassMembers.constructors(clazz);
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

	private static ClassMembers findAllMethods(Class<?> clazz, String name) throws UnknownConstructException {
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
