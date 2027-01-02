package dd.kms.zenodot.v2.java.impl.interpreter;

import com.google.common.primitives.Primitives;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.operators.BinaryOperationNode;
import dd.kms.zenodot.v2.core.operators.NumericOperations;
import dd.kms.zenodot.v2.java.api.eval.NodeException;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.impl.common.Conversions;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;

/**
 * Java operators (JLS 15.15 - 15.26). Types are checked first; values are computed only if all operands
 * are known.
 */
final class Operators
{
	/**
	 * Applies a binary operator that is neither short-circuit nor an assignment
	 */
	static Value binary(Context ctx, Node node, String operator, Value left, Value right) {
		Class<?> leftType = ctx.getEffectiveType(left).toClass();
		Class<?> rightType = ctx.getEffectiveType(right).toClass();
		Class<?> resultType;
		try {
			resultType = getBinaryResultType(ctx, node, operator, leftType, rightType);
		} catch (NodeException e) {
			throw ctx.typeError(node, e.getMessage(), left, right);
		}
		boolean isConcatenation = resultType == String.class;
		if (isConcatenation && ctx.run.collectConstructUses) {
			recordToString(ctx, ((BinaryOperationNode) node).getLeft(), leftType);
			recordToString(ctx, ((BinaryOperationNode) node).getRight(), rightType);
		}
		if (left.isIndeterminate() || right.isIndeterminate() || !ctx.isEvaluateValues()) {
			return Value.indeterminate(JavaTypes.of(resultType));
		}
		Object leftObject = left.getObject();
		Object rightObject = right.getObject();
		if (!isEqualityOperator(operator) && !isConcatenation) {
			ctx.checkIsInstanceOfDeclaredType(node, left);
			ctx.checkIsInstanceOfDeclaredType(node, right);
		}
		if (isConcatenation && !ctx.isExecuteSideEffects() && !(isPrintable(leftObject) && isPrintable(rightObject))) {
			// calls toString() of an object of the host, which may do anything
			return Value.indeterminate(JavaTypes.of(resultType));
		}
		if (isConcatenation) {
			beforeToString(ctx, ((BinaryOperationNode) node).getLeft(), leftType, leftObject);
			beforeToString(ctx, ((BinaryOperationNode) node).getRight(), rightType, rightObject);
		}
		Object result;
		try {
			result = computeBinary(operator, leftType, rightType, leftObject, rightObject);
			if (result instanceof String && Constants.isConstant(ctx, node)) {
				// equal constants are the same object (JLS 3.10.5)
				result = ((String) result).intern();
			}
		} catch (RuntimeException | OutOfMemoryError e) {
			// a loop can double a string until it is too long
			return handleException(ctx, node, JavaTypes.of(resultType), e);
		}
		return Value.of(result, JavaTypes.of(resultType));
	}

	private static void recordToString(Context ctx, Node operand, @Nullable Class<?> type) {
		if (type != null && !type.isPrimitive() && type != String.class && !Primitives.isWrapperType(type) && !type.isArray()) {
			Members.recordImplicitCall(ctx, operand, type, "toString");
		}
	}

	private static void beforeToString(Context ctx, Node operand, @Nullable Class<?> type, @Nullable Object object) {
		if (!isPrintable(object) && !object.getClass().isArray()) {
			// the elements of a generic collection can have another class than declared
			Class<?> clazz = type != null && type.isInstance(object) ? type : object.getClass();
			Members.beforeImplicitCall(ctx, operand, clazz, "toString", object);
		}
	}

	private static boolean isPrintable(@Nullable Object object) {
		return object == null || object instanceof String || Primitives.isWrapperType(object.getClass());
	}

	private static boolean isEqualityOperator(String operator) {
		return operator.equals("==") || operator.equals("!=");
	}

	private static Value handleException(Context ctx, Node node, JavaType resultType, Throwable e) {
		if (ctx.isExecution()) {
			throw Signals.fromJavaCode(node, e);
		}
		// analysis: the exception will be thrown when executing
		return Value.indeterminate(resultType);
	}

	static Class<?> getBinaryResultType(Context ctx, Node node, String operator, @Nullable Class<?> leftType, @Nullable Class<?> rightType) {
		Class<?> left = NumericOperations.unbox(leftType);
		Class<?> right = NumericOperations.unbox(rightType);
		switch (operator) {
			case "+":
				if (leftType == String.class || rightType == String.class) {
					if (leftType == void.class || rightType == void.class) {
						throw incompatible(ctx, node, operator, leftType, rightType);
					}
					return String.class;
				}
				// fall through
			case "-":
			case "*":
			case "/":
			case "%":
				checkNumeric(ctx, node, operator, leftType, rightType);
				return NumericOperations.binaryPromotion(left, right);
			case "<<":
			case ">>":
			case ">>>":
				if (!NumericOperations.isIntegralType(left) || !NumericOperations.isIntegralType(right)) {
					throw incompatible(ctx, node, operator, leftType, rightType);
				}
				return NumericOperations.unaryPromotion(left);
			case "<":
			case "<=":
			case ">":
			case ">=":
				checkNumeric(ctx, node, operator, leftType, rightType);
				return boolean.class;
			case "==":
			case "!=":
				checkEqualityOperands(ctx, node, operator, leftType, rightType);
				return boolean.class;
			case "&":
			case "|":
			case "^":
				if (left == boolean.class && right == boolean.class) {
					return boolean.class;
				}
				if (NumericOperations.isIntegralType(left) && NumericOperations.isIntegralType(right)) {
					return NumericOperations.binaryPromotion(left, right);
				}
				throw incompatible(ctx, node, operator, leftType, rightType);
			case "&&":
			case "||":
				if (left == boolean.class && right == boolean.class) {
					return boolean.class;
				}
				throw incompatible(ctx, node, operator, leftType, rightType);
			default:
				throw ctx.error(node, "Unsupported operator '" + operator + "'");
		}
	}

	private static void checkNumeric(Context ctx, Node node, String operator, @Nullable Class<?> leftType, @Nullable Class<?> rightType) {
		if (!NumericOperations.isNumericType(leftType) || !NumericOperations.isNumericType(rightType)) {
			throw incompatible(ctx, node, operator, leftType, rightType);
		}
	}

	private static void checkEqualityOperands(Context ctx, Node node, String operator, @Nullable Class<?> leftType, @Nullable Class<?> rightType) {
		if (isNumericComparison(leftType, rightType) || isBooleanComparison(leftType, rightType)) {
			return;
		}
		boolean leftIsReference = leftType == null || !leftType.isPrimitive();
		boolean rightIsReference = rightType == null || !rightType.isPrimitive();
		if (!leftIsReference || !rightIsReference) {
			throw incompatible(ctx, node, operator, leftType, rightType);
		}
		if (leftType == null || rightType == null || leftType.isAssignableFrom(rightType) || rightType.isAssignableFrom(leftType)) {
			return;
		}
		if (leftType.isInterface() || rightType.isInterface()) {
			return;
		}
		throw incompatible(ctx, node, operator, leftType, rightType);
	}

	/**
	 * Numeric comparison if both operands are numeric and at least one is primitive (JLS 15.21.1)
	 */
	private static boolean isNumericComparison(@Nullable Class<?> leftType, @Nullable Class<?> rightType) {
		return NumericOperations.isNumericType(leftType) && NumericOperations.isNumericType(rightType)
			&& (leftType.isPrimitive() || rightType.isPrimitive());
	}

	private static boolean isBooleanComparison(@Nullable Class<?> leftType, @Nullable Class<?> rightType) {
		return NumericOperations.unbox(leftType) == boolean.class && NumericOperations.unbox(rightType) == boolean.class
			&& (leftType.isPrimitive() || rightType.isPrimitive());
	}

	private static Object computeBinary(String operator, Class<?> leftType, Class<?> rightType, Object left, Object right) {
		switch (operator) {
			case "+":
				if (leftType == String.class || rightType == String.class) {
					return String.valueOf(left) + right;
				}
				// fall through
			case "-":
			case "*":
			case "/":
			case "%":
				return NumericOperations.arithmetic(operator, requireNonNull(left), requireNonNull(right));
			case "<<":
			case ">>":
			case ">>>":
				return NumericOperations.shift(operator, requireNonNull(left), requireNonNull(right));
			case "<":
			case "<=":
			case ">":
			case ">=":
				return NumericOperations.compare(operator, requireNonNull(left), requireNonNull(right));
			case "==":
			case "!=": {
				boolean equal;
				if (isNumericComparison(leftType, rightType)) {
					equal = NumericOperations.compare("==", requireNonNull(left), requireNonNull(right));
				} else if (isBooleanComparison(leftType, rightType)) {
					equal = requireNonNull(left).equals(requireNonNull(right));
				} else {
					equal = left == right;
				}
				return operator.equals("==") == equal;
			}
			case "&":
			case "|":
			case "^":
				if (left instanceof Boolean && right instanceof Boolean) {
					boolean l = (Boolean) left;
					boolean r = (Boolean) right;
					switch (operator) {
						case "&":	return l & r;
						case "|":	return l | r;
						default:	return l ^ r;
					}
				}
				return NumericOperations.bitwise(operator, requireNonNull(left), requireNonNull(right));
			default:
				throw new IllegalArgumentException("Unsupported operator '" + operator + "'");
		}
	}

	private static Object requireNonNull(@Nullable Object operand) {
		if (operand == null) {
			throw new NullPointerException("Unboxing of null");
		}
		return operand;
	}

	/**
	 * Applies {@code +}, {@code -}, {@code ~} or {@code !}
	 */
	static Value unary(Context ctx, Node node, String operator, Value operand) {
		try {
			return unaryInternal(ctx, node, operator, operand);
		} catch (NodeException e) {
			throw ctx.typeError(node, e.getMessage(), operand);
		}
	}

	private static Value unaryInternal(Context ctx, Node node, String operator, Value operand) {
		Class<?> type = ctx.getEffectiveType(operand).toClass();
		Class<?> unboxedType = NumericOperations.unbox(type);
		Class<?> resultType;
		switch (operator) {
			case "!":
				if (unboxedType != boolean.class) {
					throw incompatible(ctx, node, operator, type);
				}
				resultType = boolean.class;
				break;
			case "~":
				if (!NumericOperations.isIntegralType(unboxedType)) {
					throw incompatible(ctx, node, operator, type);
				}
				resultType = NumericOperations.unaryPromotion(unboxedType);
				break;
			case "+":
			case "-":
				if (!NumericOperations.isNumericType(unboxedType)) {
					throw incompatible(ctx, node, operator, type);
				}
				resultType = NumericOperations.unaryPromotion(unboxedType);
				break;
			default:
				throw ctx.error(node, "Unsupported operator '" + operator + "'");
		}
		if (operand.isIndeterminate() || !ctx.isEvaluateValues()) {
			return Value.indeterminate(JavaTypes.of(resultType));
		}
		Object object = operand.getObject();
		ctx.checkIsInstanceOfDeclaredType(node, operand);
		try {
			Object result = operator.equals("!")
				? (Object) !(Boolean) requireNonNull(object)
				: NumericOperations.unary(operator, requireNonNull(object));
			return Value.of(result, JavaTypes.of(resultType));
		} catch (RuntimeException e) {
			return handleException(ctx, node, JavaTypes.of(resultType), e);
		}
	}

	/**
	 * Converts a value for an assignment to a variable of type {@code targetType} (JLS 5.2), including the
	 * narrowing of constant int values to byte, short and char
	 */
	static Value convertForAssignment(Context ctx, Node node, Value value, JavaType targetType) {
		Class<?> targetClass = targetType.toClass();
		JavaType sourceType = ctx.getEffectiveType(value);
		Class<?> sourceClass = sourceType.toClass();
		Object object = value.getObjectOrIndeterminate();
		if (targetClass == null) {
			// a user variable that has been created with the value null and without a type accepts everything
			return Value.of(object, targetType);
		}
		if (!Conversions.isAssignable(sourceClass, targetClass)) {
			Object constant = Constants.getValue(ctx, node);
			if (Constants.isNarrowable(constant, sourceClass, targetClass)) {
				return Value.of(NumericOperations.convert(constant, targetClass), targetType);
			}
			Class<?> declaredClass = value.getDeclaredClass();
			if (sourceClass != declaredClass && Conversions.isAssignable(declaredClass, targetClass)) {
				return JavaHandlers.failedCast(ctx, node, sourceType, targetType);
			}
			if (ctx.isExecution() && !ctx.isUseRuntimeTypes()) {
				// the analysis has accepted the assignment, because it did not know all type arguments, e.g. for the result of a lambda
				return JavaHandlers.failedCast(ctx, node, sourceType, targetType);
			}
			throw ctx.typeError(node, "Cannot assign a value of type '" + sourceType.getName() + "' to type '" + targetType.getName() + "'", value);
		}
		if (object == Value.INDETERMINATE) {
			return Value.indeterminate(targetType);
		}
		try {
			return Value.of(Conversions.convert(object, targetClass), targetType);
		} catch (RuntimeException e) {
			return handleException(ctx, node, targetType, e);
		}
	}

	/**
	 * Checks a compound assignment {@code E1 op= E2}, which means {@code E1 = (T) ((E1) op (E2))} (JLS 15.26.2):
	 * except for {@code +=} with a string as result, the variable must have a numeric or boolean type, and the result
	 * must be castable to it. E.g., {@code Character c; c += 1} is invalid because {@code (Character) int} is.
	 */
	static void checkCompoundAssignment(Context ctx, Node node, String operator, Value variable, Value result) {
		Class<?> variableClass = variable.getDeclaredClass();
		Class<?> resultClass = result.getDeclaredClass();
		if (resultClass == String.class && variableClass != null && variableClass.isAssignableFrom(String.class)) {
			// e.g. Object o; o += "b"
			return;
		}
		Class<?> unboxedVariableClass = NumericOperations.unbox(variableClass);
		boolean validVariableType = unboxedVariableClass != null && (NumericOperations.isNumericType(unboxedVariableClass) || unboxedVariableClass == boolean.class);
		if (!validVariableType || resultClass == null || !Conversions.isCastable(resultClass, variableClass) || !resultClass.isPrimitive() && !variableClass.isAssignableFrom(resultClass) && !variableClass.isPrimitive()) {
			throw ctx.typeError(node, "Operator '" + operator + "' cannot be applied to '" + typeName(variableClass) + "' and '" + typeName(resultClass) + "'", variable, result);
		}
		if (!variableClass.isPrimitive() && resultClass.isPrimitive() && Primitives.wrap(resultClass) != variableClass) {
			// e.g. Short s; s += 1: (Short) int is no valid cast
			throw ctx.typeError(node, "Operator '" + operator + "' cannot be applied to '" + typeName(variableClass) + "' and '" + typeName(resultClass) + "'", variable, result);
		}
	}

	/**
	 * Converts the result of a compound assignment or an increment back to the type of the variable
	 */
	static Value castBack(Context ctx, Node node, Value value, JavaType targetType) {
		Class<?> targetClass = targetType.toClass();
		Object object = value.getObjectOrIndeterminate();
		if (object == Value.INDETERMINATE) {
			return Value.indeterminate(targetType);
		}
		try {
			Class<?> unboxedTarget = NumericOperations.unbox(targetClass);
			Object converted = unboxedTarget != null && NumericOperations.isNumericType(unboxedTarget)
				? NumericOperations.convert(requireNonNull(object), unboxedTarget)
				: object;
			return Value.of(converted, targetType);
		} catch (RuntimeException e) {
			return handleException(ctx, node, targetType, e);
		}
	}

	private static RuntimeException incompatible(Context ctx, Node node, String operator, @Nullable Class<?>... types) {
		StringBuilder message = new StringBuilder("Operator '").append(operator).append("' cannot be applied to ");
		for (int i = 0; i < types.length; i++) {
			if (i > 0) {
				message.append(" and ");
			}
			message.append("'").append(typeName(types[i])).append("'");
		}
		return ctx.error(node, message.toString());
	}

	static String typeName(@Nullable Class<?> type) {
		return JavaTypes.of(type).getName();
	}
}
