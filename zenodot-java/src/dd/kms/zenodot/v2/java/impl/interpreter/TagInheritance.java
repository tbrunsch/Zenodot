package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.api.tags.ClassMembers;
import dd.kms.zenodot.v2.java.common.ReflectionUtils;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;

/**
 * The Java rules of tag inheritance:
 * <ul>
 *     <li>A class inherits the tags of its supertypes.</li>
 *     <li>A method inherits the tags of the methods it overrides. If the class of the object is known, then the method that is
 *     executed counts, too: a call of {@code Object.toString()} on a {@code Channel} has the tags of {@code Channel.toString()}. The same
 *     holds for a method the compiler has generated to call another one (bridge method).</li>
 *     <li>A member has the tags of all {@link ClassMembers} that contain it. It does not inherit the tags of its class.</li>
 * </ul>
 */
final class TagInheritance
{
	/**
	 * Returns the constructs {@code construct} inherits tags from
	 *
	 * @param targetClass	the class of the object whose field or method is accessed, or {@code null} if it is not known or if there is no
	 *						object
	 */
	static Collection<?> getAncestors(Object construct, @Nullable Class<?> targetClass) {
		if (construct instanceof Class) {
			return getSuperTypes((Class<?>) construct);
		}
		if (!(construct instanceof Member)) {
			return Collections.emptyList();
		}
		Member member = (Member) construct;
		Class<?> declaringClass = member.getDeclaringClass();
		Set<Object> ancestors = new LinkedHashSet<>();
		if (member instanceof Constructor || Modifier.isStatic(member.getModifiers())) {
			addClassMembers(ancestors, declaringClass, member);
			return ancestors;
		}
		// the class of a target can be more general if an extension passes a wrong object
		Class<?> clazz = targetClass != null && declaringClass.isAssignableFrom(targetClass) ? targetClass : declaringClass;
		Set<Member> versions = new LinkedHashSet<>();
		versions.add(member);
		if (member instanceof Method) {
			Method executedMethod = getExecutedMethod((Method) member, clazz);
			List<Method> methods = new ArrayList<>(Arrays.asList(executedMethod, (Method) member));
			// a script can get a bridge method with reflection
			methods.addAll(ReflectionUtils.getBridgedMethods((Method) member, clazz));
			versions.addAll(methods);
			for (Method method : methods) {
				// seen from an enum, Comparable.compareTo has another parameter type than seen from Enum, so both classes are needed
				versions.addAll(ReflectionUtils.getBaseMethods(method));
				versions.addAll(ReflectionUtils.getBaseMethods(method, clazz));
			}
		}
		Set<Class<?>> classes = getSuperTypes(clazz);
		classes.add(clazz);
		// interfaces have the methods of Object, too
		classes.add(Object.class);
		for (Member version : versions) {
			for (Class<?> c : classes) {
				if (version.getDeclaringClass().isAssignableFrom(c)) {
					addClassMembers(ancestors, c, version);
				}
			}
		}
		ancestors.addAll(versions);
		ancestors.remove(construct);
		return ancestors;
	}

	private static void addClassMembers(Set<Object> ancestors, Class<?> clazz, Member member) {
		ancestors.add(ClassMembers.all(clazz));
		ancestors.add(ClassMembers.member(clazz, member));
		if (member instanceof Constructor) {
			ancestors.add(ClassMembers.constructors(clazz));
		} else if (member instanceof Executable) {
			ancestors.add(ClassMembers.methods(clazz, member.getName()));
		}
	}

	/**
	 * Returns the method that is executed if {@code method} is called on an instance of {@code clazz}. If {@code clazz} is an interface, the
	 * method may be overridden further.
	 */
	private static Method getExecutedMethod(Method method, Class<?> clazz) {
		for (Class<?> c = clazz; c != null && c != method.getDeclaringClass(); c = c.getSuperclass()) {
			for (Method declaredMethod : c.getDeclaredMethods()) {
				if (!declaredMethod.isSynthetic() && declaredMethod.getName().equals(method.getName()) && ReflectionUtils.getBaseMethods(declaredMethod, clazz).contains(method)) {
					return declaredMethod;
				}
			}
		}
		return method;
	}

	private static Set<Class<?>> getSuperTypes(Class<?> clazz) {
		Set<Class<?>> superTypes = new LinkedHashSet<>();
		Deque<Class<?>> classesToProcess = new ArrayDeque<>();
		classesToProcess.add(clazz);
		while (!classesToProcess.isEmpty()) {
			Class<?> currentClass = classesToProcess.removeFirst();
			Class<?> superClass = currentClass.getSuperclass();
			if (superClass != null && superTypes.add(superClass)) {
				classesToProcess.add(superClass);
			}
			for (Class<?> superInterface : currentClass.getInterfaces()) {
				if (superTypes.add(superInterface)) {
					classesToProcess.add(superInterface);
				}
			}
		}
		return superTypes;
	}
}
