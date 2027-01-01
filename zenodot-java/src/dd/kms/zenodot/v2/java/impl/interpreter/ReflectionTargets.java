package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.access.AccessCall;
import dd.kms.zenodot.v2.core.access.AccessTarget;
import dd.kms.zenodot.v2.java.api.ResolverBuilder;
import dd.kms.zenodot.v2.java.api.tags.ClassMembers;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.List;

/**
 * What {@code java.lang.reflect} accesses: {@code method.invoke(object)} is also a call of the method {@code method} stands for. Other ways to call members
 * indirectly are not covered, e.g. method handles and {@code java.beans}.
 */
final class ReflectionTargets
{
	private static final String[]	FIELD_VALUE_TYPES	= { "", "Boolean", "Byte", "Char", "Short", "Int", "Long", "Float", "Double" };

	static void register(ResolverBuilder resolver) {
		resolver.accessTargets(ClassMembers.methods(Method.class, "invoke"), ReflectionTargets::getInvokedMethod);
		resolver.accessTargets(ClassMembers.methods(Constructor.class, "newInstance"), ReflectionTargets::getInvokedConstructor);
		resolver.accessTargets(ClassMembers.methods(Class.class, "newInstance"), ReflectionTargets::getDefaultConstructor);
		for (String type : FIELD_VALUE_TYPES) {
			resolver.accessTargets(ClassMembers.methods(Field.class, "get" + type), ReflectionTargets::getReadField);
			resolver.accessTargets(ClassMembers.methods(Field.class, "set" + type), ReflectionTargets::getWrittenField);
		}
	}

	private static List<AccessTarget> getInvokedMethod(AccessCall call) {
		Method method = (Method) call.getInstance();
		// like Java, ignore the object for a static method
		Object instance = Modifier.isStatic(method.getModifiers()) ? null : call.getArgument(0);
		return Collections.singletonList(AccessTarget.callOn(instance, method, toArray(call.getArgument(1))));
	}

	private static List<AccessTarget> getInvokedConstructor(AccessCall call) {
		return Collections.singletonList(AccessTarget.call(call.getInstance(), toArray(call.getArgument(0))));
	}

	private static List<AccessTarget> getDefaultConstructor(AccessCall call) {
		Class<?> clazz = (Class<?>) call.getInstance();
		for (Constructor<?> constructor : clazz.getDeclaredConstructors()) {
			if (constructor.getParameterCount() == 0) {
				return Collections.singletonList(AccessTarget.call(constructor));
			}
		}
		// the call will fail
		return Collections.singletonList(AccessTarget.call(clazz));
	}

	private static List<AccessTarget> getReadField(AccessCall call) {
		Field field = (Field) call.getInstance();
		return Collections.singletonList(AccessTarget.read(getFieldOwner(field, call), field));
	}

	private static List<AccessTarget> getWrittenField(AccessCall call) {
		Field field = (Field) call.getInstance();
		return Collections.singletonList(AccessTarget.write(getFieldOwner(field, call), field, call.getArgument(1)));
	}

	private static Object getFieldOwner(Field field, AccessCall call) {
		return Modifier.isStatic(field.getModifiers()) ? null : call.getArgument(0);
	}

	/**
	 * Java accepts {@code null} if there are no arguments
	 */
	private static Object[] toArray(Object arguments) {
		return arguments == null ? new Object[0] : (Object[]) arguments;
	}

	private ReflectionTargets() {}
}
