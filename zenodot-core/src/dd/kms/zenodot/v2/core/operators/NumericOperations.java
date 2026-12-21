package dd.kms.zenodot.v2.core.operators;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Numeric operations with Java's promotion rules (JLS 5.6). Types are primitive classes or their wrappers;
 * values are wrapper objects ({@link Number} or {@link Character}). Operators are given by their Java
 * symbol, e.g. {@code "+"} or {@code ">>>"}.
 */
public final class NumericOperations
{
	private static final List<Class<?>>			NUMERIC_TYPES	= Arrays.asList(byte.class, short.class, char.class, int.class, long.class, float.class, double.class);
	private static final Map<Class<?>, Class<?>>	WRAPPER_TO_PRIMITIVE	= new HashMap<>();

	static {
		WRAPPER_TO_PRIMITIVE.put(Boolean.class, boolean.class);
		WRAPPER_TO_PRIMITIVE.put(Byte.class, byte.class);
		WRAPPER_TO_PRIMITIVE.put(Short.class, short.class);
		WRAPPER_TO_PRIMITIVE.put(Character.class, char.class);
		WRAPPER_TO_PRIMITIVE.put(Integer.class, int.class);
		WRAPPER_TO_PRIMITIVE.put(Long.class, long.class);
		WRAPPER_TO_PRIMITIVE.put(Float.class, float.class);
		WRAPPER_TO_PRIMITIVE.put(Double.class, double.class);
	}

	/**
	 * Returns the primitive type of a primitive or wrapper type, or {@code null} for other types
	 */
	@Nullable
	public static Class<?> unbox(@Nullable Class<?> type) {
		if (type == null) {
			return null;
		}
		return type.isPrimitive() ? type : WRAPPER_TO_PRIMITIVE.get(type);
	}

	public static boolean isNumericType(@Nullable Class<?> type) {
		return NUMERIC_TYPES.contains(unbox(type));
	}

	public static boolean isIntegralType(@Nullable Class<?> type) {
		Class<?> primitiveType = unbox(type);
		return primitiveType == byte.class || primitiveType == short.class || primitiveType == char.class
			|| primitiveType == int.class || primitiveType == long.class;
	}

	/**
	 * Unary numeric promotion (JLS 5.6.1): {@code byte}, {@code short} and {@code char} become {@code int}
	 *
	 * @throws IllegalArgumentException if the type is not numeric
	 */
	public static Class<?> unaryPromotion(Class<?> type) {
		Class<?> primitiveType = checkNumeric(type);
		return primitiveType == byte.class || primitiveType == short.class || primitiveType == char.class
			? int.class
			: primitiveType;
	}

	/**
	 * Binary numeric promotion (JLS 5.6.2)
	 *
	 * @throws IllegalArgumentException if one of the types is not numeric
	 */
	public static Class<?> binaryPromotion(Class<?> type1, Class<?> type2) {
		Class<?> primitiveType1 = checkNumeric(type1);
		Class<?> primitiveType2 = checkNumeric(type2);
		if (primitiveType1 == double.class || primitiveType2 == double.class) {
			return double.class;
		}
		if (primitiveType1 == float.class || primitiveType2 == float.class) {
			return float.class;
		}
		if (primitiveType1 == long.class || primitiveType2 == long.class) {
			return long.class;
		}
		return int.class;
	}

	/**
	 * Converts a numeric value to the primitive numeric type {@code targetType} (widening or narrowing) and
	 * returns it as wrapper object
	 */
	public static Object convert(Object value, Class<?> targetType) {
		Class<?> primitiveTargetType = checkNumeric(targetType);
		if (value instanceof Character) {
			value = (int) (Character) value;
		}
		if (!(value instanceof Number)) {
			throw new IllegalArgumentException("Not a numeric value: " + value);
		}
		Number number = (Number) value;
		if (primitiveTargetType == byte.class)		return number.byteValue();
		if (primitiveTargetType == short.class)		return number.shortValue();
		if (primitiveTargetType == char.class)		return (char) number.intValue();
		if (primitiveTargetType == int.class)		return number.intValue();
		if (primitiveTargetType == long.class)		return number.longValue();
		if (primitiveTargetType == float.class)		return number.floatValue();
		return number.doubleValue();
	}

	/**
	 * Applies {@code +}, {@code -}, {@code *}, {@code /} or {@code %} after binary numeric promotion
	 */
	public static Object arithmetic(String operator, Object value1, Object value2) {
		Class<?> type = binaryPromotion(value1.getClass(), value2.getClass());
		Object a = convert(value1, type);
		Object b = convert(value2, type);
		if (type == int.class) {
			int x = (Integer) a, y = (Integer) b;
			switch (operator) {
				case "+": return x + y;
				case "-": return x - y;
				case "*": return x * y;
				case "/": return x / y;
				case "%": return x % y;
			}
		} else if (type == long.class) {
			long x = (Long) a, y = (Long) b;
			switch (operator) {
				case "+": return x + y;
				case "-": return x - y;
				case "*": return x * y;
				case "/": return x / y;
				case "%": return x % y;
			}
		} else if (type == float.class) {
			float x = (Float) a, y = (Float) b;
			switch (operator) {
				case "+": return x + y;
				case "-": return x - y;
				case "*": return x * y;
				case "/": return x / y;
				case "%": return x % y;
			}
		} else {
			double x = (Double) a, y = (Double) b;
			switch (operator) {
				case "+": return x + y;
				case "-": return x - y;
				case "*": return x * y;
				case "/": return x / y;
				case "%": return x % y;
			}
		}
		throw new IllegalArgumentException("Unsupported arithmetic operator '" + operator + "'");
	}

	/**
	 * Applies {@code <}, {@code <=}, {@code >}, {@code >=}, {@code ==} or {@code !=} after binary numeric
	 * promotion
	 */
	public static boolean compare(String operator, Object value1, Object value2) {
		Class<?> type = binaryPromotion(value1.getClass(), value2.getClass());
		Object a = convert(value1, type);
		Object b = convert(value2, type);
		if (type == int.class || type == long.class) {
			long x = ((Number) a).longValue(), y = ((Number) b).longValue();
			switch (operator) {
				case "<":	return x < y;
				case "<=":	return x <= y;
				case ">":	return x > y;
				case ">=":	return x >= y;
				case "==":	return x == y;
				case "!=":	return x != y;
			}
		} else if (type == float.class) {
			float x = (Float) a, y = (Float) b;
			switch (operator) {
				case "<":	return x < y;
				case "<=":	return x <= y;
				case ">":	return x > y;
				case ">=":	return x >= y;
				case "==":	return x == y;
				case "!=":	return x != y;
			}
		} else {
			double x = (Double) a, y = (Double) b;
			switch (operator) {
				case "<":	return x < y;
				case "<=":	return x <= y;
				case ">":	return x > y;
				case ">=":	return x >= y;
				case "==":	return x == y;
				case "!=":	return x != y;
			}
		}
		throw new IllegalArgumentException("Unsupported comparison operator '" + operator + "'");
	}

	/**
	 * Applies {@code &}, {@code |} or {@code ^} to integral values after binary numeric promotion
	 */
	public static Object bitwise(String operator, Object value1, Object value2) {
		Class<?> type = binaryPromotion(value1.getClass(), value2.getClass());
		if (type == int.class) {
			int x = (Integer) convert(value1, int.class), y = (Integer) convert(value2, int.class);
			switch (operator) {
				case "&": return x & y;
				case "|": return x | y;
				case "^": return x ^ y;
			}
		} else if (type == long.class) {
			long x = (Long) convert(value1, long.class), y = (Long) convert(value2, long.class);
			switch (operator) {
				case "&": return x & y;
				case "|": return x | y;
				case "^": return x ^ y;
			}
		}
		throw new IllegalArgumentException("Operator '" + operator + "' cannot be applied to " + type);
	}

	/**
	 * Applies {@code <<}, {@code >>} or {@code >>>}. Each operand is promoted separately (JLS 15.19).
	 */
	public static Object shift(String operator, Object value, Object distance) {
		Class<?> type = unaryPromotion(value.getClass());
		long shiftDistance = ((Number) convert(distance, long.class)).longValue();
		if (type == int.class) {
			int x = (Integer) convert(value, int.class);
			switch (operator) {
				case "<<":	return x << shiftDistance;
				case ">>":	return x >> shiftDistance;
				case ">>>":	return x >>> shiftDistance;
			}
		} else if (type == long.class) {
			long x = (Long) convert(value, long.class);
			switch (operator) {
				case "<<":	return x << shiftDistance;
				case ">>":	return x >> shiftDistance;
				case ">>>":	return x >>> shiftDistance;
			}
		}
		throw new IllegalArgumentException("Operator '" + operator + "' cannot be applied to " + type);
	}

	/**
	 * Applies the unary operators {@code +}, {@code -} or {@code ~} after unary numeric promotion
	 */
	public static Object unary(String operator, Object value) {
		Class<?> type = unaryPromotion(value.getClass());
		Object a = convert(value, type);
		switch (operator) {
			case "+":
				return a;
			case "-":
				if (type == int.class)		return -(Integer) a;
				if (type == long.class)		return -(Long) a;
				if (type == float.class)	return -(Float) a;
				return -(Double) a;
			case "~":
				if (type == int.class)		return ~(Integer) a;
				if (type == long.class)		return ~(Long) a;
				throw new IllegalArgumentException("Operator '~' cannot be applied to " + type);
			default:
				throw new IllegalArgumentException("Unsupported unary operator '" + operator + "'");
		}
	}

	private static Class<?> checkNumeric(Class<?> type) {
		Class<?> primitiveType = unbox(type);
		if (!NUMERIC_TYPES.contains(primitiveType)) {
			throw new IllegalArgumentException("Not a numeric type: " + type);
		}
		return primitiveType;
	}
}
