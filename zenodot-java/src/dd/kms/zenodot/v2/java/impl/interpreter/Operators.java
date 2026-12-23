package dd.kms.zenodot.v2.java.impl.interpreter;

import com.google.common.primitives.Primitives;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.operators.BinaryOperationNode;
import dd.kms.zenodot.v2.core.operators.NumericOperations;
import dd.kms.zenodot.v2.core.operators.UnaryOperationNode;
import dd.kms.zenodot.v2.core.parselets.LiteralNode;
import dd.kms.zenodot.v2.core.parselets.ParenthesizedNode;
import dd.kms.zenodot.v2.java.api.eval.NodeException;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.common.ReflectionUtils;
import dd.kms.zenodot.v2.java.impl.matching.MatchRatings;
import dd.kms.zenodot.v2.java.syntax.nodes.CastNode;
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
		Object leftObject = left.getObject();
		Object rightObject = right.getObject();
		if (leftObject == Value.INDETERMINATE || rightObject == Value.INDETERMINATE || !ctx.isEvaluateValues()) {
			return Value.indeterminate(JavaTypes.of(resultType));
		}
		if (!isEqualityOperator(operator) && resultType != String.class) {
			ctx.checkIsInstanceOfDeclaredType(node, left);
			ctx.checkIsInstanceOfDeclaredType(node, right);
		}
		Object result;
		try {
			result = computeBinary(operator, leftType, rightType, leftObject, rightObject);
		} catch (RuntimeException e) {
			return handleException(ctx, node, JavaTypes.of(resultType), e);
		}
		return Value.of(result, JavaTypes.of(resultType));
	}

	private static boolean isEqualityOperator(String operator) {
		return operator.equals("==") || operator.equals("!=");
	}

	private static Value handleException(Context ctx, Node node, JavaType resultType, RuntimeException e) {
		if (ctx.isExecution()) {
			throw new Signals.ScriptException(node, e);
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
		Object object = operand.getObject();
		if (object == Value.INDETERMINATE || !ctx.isEvaluateValues()) {
			return Value.indeterminate(JavaTypes.of(resultType));
		}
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
		Object object = value.getObject();
		boolean convertible = targetClass == null || isAssignable(sourceClass, targetClass)
			|| isConstantExpression(node) && isNarrowableConstant(object, sourceClass, targetClass);
		if (!convertible) {
			Class<?> declaredClass = value.getDeclaredClass();
			if (sourceClass != declaredClass && isAssignable(declaredClass, targetClass)) {
				return JavaHandlers.failedCast(ctx, node, sourceType, targetType);
			}
			throw ctx.typeError(node, "Cannot assign a value of type '" + sourceType.getName() + "' to type '" + targetType.getName() + "'", value);
		}
		if (object == Value.INDETERMINATE || targetClass == null) {
			return Value.indeterminate(targetType);
		}
		try {
			Object convertedObject = ReflectionUtils.convertTo(object, targetClass, true);
			return Value.of(convertedObject, targetType);
		} catch (RuntimeException e) {
			return handleException(ctx, node, targetType, e);
		}
	}

	/**
	 * Returns whether a value of type {@code sourceClass} can be assigned to a variable of type
	 * {@code targetClass}. Since type arguments are not always known, a value of a reference type may also be
	 * assigned if a cast would be valid, e.g. the result of {@code list.get(0)} to a {@code String} if the list
	 * has been passed as {@code this}. The type is then checked at runtime.
	 */
	static boolean isAssignable(@Nullable Class<?> sourceClass, Class<?> targetClass) {
		if (MatchRatings.isConvertibleTo(sourceClass, targetClass)) {
			return true;
		}
		return sourceClass != null && !sourceClass.isPrimitive() && JavaHandlers.isCastable(sourceClass, targetClass);
	}

	/**
	 * Whether {@code node} is a constant expression in the sense of JLS 15.29, as far as it matters for the
	 * narrowing of int constants: literals and operators and casts applied to them. Constant variables are
	 * not considered.
	 */
	private static boolean isConstantExpression(Node node) {
		if (node instanceof LiteralNode) {
			return ((LiteralNode) node).getValue() != null;
		}
		if (node instanceof ParenthesizedNode) {
			return isConstantExpression(((ParenthesizedNode) node).getExpression());
		}
		if (node instanceof UnaryOperationNode) {
			UnaryOperationNode unaryNode = (UnaryOperationNode) node;
			return !unaryNode.getOperator().equals("++") && !unaryNode.getOperator().equals("--") && isConstantExpression(unaryNode.getOperand());
		}
		if (node instanceof BinaryOperationNode) {
			BinaryOperationNode binaryNode = (BinaryOperationNode) node;
			return !binaryNode.getOperator().endsWith("=") || isComparison(binaryNode.getOperator())
				? isConstantExpression(binaryNode.getLeft()) && isConstantExpression(binaryNode.getRight())
				: false;
		}
		if (node instanceof CastNode) {
			return isConstantExpression(((CastNode) node).getOperand());
		}
		return false;
	}

	private static boolean isComparison(String operator) {
		return operator.equals("==") || operator.equals("!=") || operator.equals("<=") || operator.equals(">=");
	}

	private static boolean isNarrowableConstant(@Nullable Object object, @Nullable Class<?> sourceClass, Class<?> targetClass) {
		if (!(object instanceof Number || object instanceof Character) || NumericOperations.unbox(sourceClass) != int.class && NumericOperations.unbox(sourceClass) != char.class && NumericOperations.unbox(sourceClass) != short.class && NumericOperations.unbox(sourceClass) != byte.class) {
			return false;
		}
		Class<?> unboxedTarget = NumericOperations.unbox(targetClass);
		if (unboxedTarget != byte.class && unboxedTarget != short.class && unboxedTarget != char.class) {
			return false;
		}
		if (!targetClass.isPrimitive() && unboxedTarget == null) {
			return false;
		}
		int intValue = object instanceof Character ? (Character) object : ((Number) object).intValue();
		if (unboxedTarget == byte.class)	return Byte.MIN_VALUE <= intValue && intValue <= Byte.MAX_VALUE;
		if (unboxedTarget == short.class)	return Short.MIN_VALUE <= intValue && intValue <= Short.MAX_VALUE;
		return Character.MIN_VALUE <= intValue && intValue <= Character.MAX_VALUE;
	}

	/**
	 * Checks a compound assignment {@code E1 op= E2}, which means {@code E1 = (T) ((E1) op (E2))} (JLS 15.26.2):
	 * except for {@code +=} on strings, the variable must have a numeric or boolean type, and the result must
	 * be castable to it. E.g., {@code Character c; c += 1} is invalid because {@code (Character) int} is.
	 */
	static void checkCompoundAssignment(Context ctx, Node node, String operator, Value variable, Value result) {
		Class<?> variableClass = variable.getDeclaredClass();
		if (operator.equals("+=") && variableClass == String.class) {
			return;
		}
		Class<?> unboxedVariableClass = NumericOperations.unbox(variableClass);
		boolean validVariableType = unboxedVariableClass != null && (NumericOperations.isNumericType(unboxedVariableClass) || unboxedVariableClass == boolean.class);
		Class<?> resultClass = result.getDeclaredClass();
		if (!validVariableType || resultClass == null || !JavaHandlers.isCastable(resultClass, variableClass) || !resultClass.isPrimitive() && !variableClass.isAssignableFrom(resultClass) && !variableClass.isPrimitive()) {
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
		if (targetClass == String.class) {
			return value.withDeclaredType(targetType);
		}
		Object object = value.getObject();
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
