package dd.kms.zenodot.v2.java.impl.common;

import com.google.common.primitives.Primitives;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.operators.NumericOperations;

import java.lang.reflect.Modifier;

/**
 * The conversions of Java (JLS 5): which types can be converted to each other, and the conversion of values.<br>
 * <br>
 * A source type of {@code null} is the type of the literal {@code null}.
 */
public final class Conversions
{
	/**
	 * Returns whether two types are the same primitive type or whether {@code source} can be widened to {@code target}
	 * (JLS 5.1.2). It is false if one of the types is not primitive.
	 */
	public static boolean isIdentityOrWidening(Class<?> source, Class<?> target) {
		if (!source.isPrimitive() || !target.isPrimitive()) {
			return false;
		}
		if (source == target) {
			return true;
		}
		if (!NumericOperations.isNumericType(source) || !NumericOperations.isNumericType(target) || target == char.class) {
			return false;
		}
		return source == char.class ? getWidth(target) >= getWidth(int.class) : getWidth(source) < getWidth(target);
	}

	private static int getWidth(Class<?> numericType) {
		if (numericType == byte.class)	return 1;
		if (numericType == short.class)	return 2;
		if (numericType == int.class)	return 3;
		if (numericType == long.class)	return 4;
		if (numericType == float.class)	return 5;
		return 6;
	}

	/**
	 * Returns whether a value of type {@code source} can be passed to a parameter of type {@code target} (JLS 5.3)
	 */
	public static boolean isConvertible(@Nullable Class<?> source, Class<?> target) {
		if (source == target) {
			return true;
		}
		if (source == null) {
			return !target.isPrimitive();
		}
		if (source == void.class || target == void.class) {
			return false;
		}
		return target.isPrimitive()
			? isIdentityOrWidening(Primitives.unwrap(source), target)
			: target.isAssignableFrom(Primitives.wrap(source));
	}

	/**
	 * Returns whether a value of type {@code source} can be assigned to a variable of type {@code target}. Since type
	 * arguments are not always known, a value of a reference type may also be assigned if a cast would be valid, e.g. the
	 * result of {@code list.get(0)} to a {@code String} if the list has been passed as {@code this}. The type is then
	 * checked at runtime.
	 */
	public static boolean isAssignable(@Nullable Class<?> source, Class<?> target) {
		return isConvertible(source, target) || source != null && !source.isPrimitive() && isCastable(source, target);
	}

	/**
	 * Returns whether a cast is valid (JLS 5.5)
	 */
	public static boolean isCastable(@Nullable Class<?> source, Class<?> target) {
		if (isConvertible(source, target)) {
			return source != void.class;
		}
		if (source == null || source == void.class || target == void.class) {
			return false;
		}
		if (source.isPrimitive()) {
			return NumericOperations.isNumericType(source) && target.isPrimitive() && NumericOperations.isNumericType(target);
		}
		if (target.isPrimitive()) {
			// e.g. (int) object
			return source.isAssignableFrom(Primitives.wrap(target));
		}
		return isReferenceCastable(source, target);
	}

	private static boolean isReferenceCastable(Class<?> source, Class<?> target) {
		if (source.isAssignableFrom(target) || target.isAssignableFrom(source)) {
			return true;
		}
		if (source.isArray() && target.isArray()) {
			Class<?> sourceComponent = source.getComponentType();
			Class<?> targetComponent = target.getComponentType();
			return !sourceComponent.isPrimitive() && !targetComponent.isPrimitive() && isReferenceCastable(sourceComponent, targetComponent);
		}
		if (source.isArray() || target.isArray()) {
			return false;
		}
		return source.isInterface() && !Modifier.isFinal(target.getModifiers())
			|| target.isInterface() && !Modifier.isFinal(source.getModifiers());
	}

	/**
	 * Converts a value to {@code target} by unboxing and widening. A value that would have to be narrowed is not
	 * converted.
	 *
	 * @throws NullPointerException	if {@code value} is {@code null} and {@code target} is primitive
	 * @throws ClassCastException	if the value cannot be converted
	 */
	@Nullable
	public static Object convert(@Nullable Object value, Class<?> target) {
		if (value == null) {
			if (target.isPrimitive() && target != void.class) {
				throw new NullPointerException("Cannot convert null to '" + target.getName() + "'");
			}
			return null;
		}
		if (Primitives.wrap(target).isInstance(value)) {
			return value;
		}
		if (target.isPrimitive() && isIdentityOrWidening(Primitives.unwrap(value.getClass()), target)) {
			return NumericOperations.convert(value, target);
		}
		throw new ClassCastException("Cannot cast '" + value.getClass().getName() + "' to '" + target.getName() + "'");
	}

	/**
	 * Like {@link #convert}, but also narrows numbers if {@code target} is primitive
	 */
	@Nullable
	public static Object cast(@Nullable Object value, Class<?> target) {
		boolean isNumeric = value instanceof Number || value instanceof Character;
		return isNumeric && target.isPrimitive() && NumericOperations.isNumericType(target) && NumericOperations.isNumericType(value.getClass())
			? NumericOperations.convert(value, target)
			: convert(value, target);
	}
}
