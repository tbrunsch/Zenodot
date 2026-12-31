package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.operators.BinaryOperationNode;
import dd.kms.zenodot.v2.core.operators.NumericOperations;
import dd.kms.zenodot.v2.core.operators.UnaryOperationNode;
import dd.kms.zenodot.v2.core.parselets.LiteralNode;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.core.parselets.ParenthesizedNode;
import dd.kms.zenodot.v2.java.api.eval.NodeException;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.syntax.JavaGrammar;
import dd.kms.zenodot.v2.java.syntax.nodes.CastNode;
import dd.kms.zenodot.v2.java.syntax.nodes.ConditionalNode;
import dd.kms.zenodot.v2.java.syntax.nodes.TypeNode;
import dd.kms.zenodot.v2.java.types.JavaType;

/**
 * Constant expressions (JLS 15.29): literals, constant variables, and the operators, casts and conditionals applied to them. A
 * constant variable is a final local variable of a primitive type or {@code String} whose initializer is constant (JLS 4.12.4).
 * Fields are not considered: reading a static field can initialize its class, which runs code.<br>
 * <br>
 * The value of a constant matters for the rules of Java even where only types are determined, e.g. in
 * {@code byte b = -1;}.
 */
final class Constants
{
	private static final String	CONSTANT	= "constant";

	static boolean isConstant(Context ctx, Node node) {
		if (node instanceof NameNode) {
			return ctx.getConstant(((NameNode) node).getName()) != null;
		}
		if (node instanceof LiteralNode) {
			return ((LiteralNode) node).getValue() != null;
		}
		if (node instanceof ParenthesizedNode) {
			return isConstant(ctx, ((ParenthesizedNode) node).getExpression());
		}
		if (node instanceof UnaryOperationNode) {
			UnaryOperationNode unaryNode = (UnaryOperationNode) node;
			String operator = unaryNode.getOperator();
			return !operator.equals("++") && !operator.equals("--") && isConstant(ctx, unaryNode.getOperand());
		}
		if (node instanceof BinaryOperationNode) {
			BinaryOperationNode binaryNode = (BinaryOperationNode) node;
			return !JavaGrammar.ASSIGNMENT_OPERATORS.contains(binaryNode.getOperator()) && isConstant(ctx, binaryNode.getLeft()) && isConstant(ctx, binaryNode.getRight());
		}
		if (node instanceof CastNode) {
			CastNode castNode = (CastNode) node;
			return isPrimitiveOrString(castNode.getType()) && isConstant(ctx, castNode.getOperand());
		}
		if (node instanceof ConditionalNode) {
			ConditionalNode conditional = (ConditionalNode) node;
			return isConstant(ctx, conditional.getCondition()) && isConstant(ctx, conditional.getThenExpression()) && isConstant(ctx, conditional.getElseExpression());
		}
		return false;
	}

	private static boolean isPrimitiveOrString(TypeNode type) {
		return type.getDimensions() == 0
			&& (JavaGrammar.isPrimitiveTypeName(type) || type.getNameParts().size() == 1 && type.getNameParts().get(0).getName().equals("String"));
	}

	/**
	 * Returns the value of a constant expression, or {@code null} if the expression is not constant
	 */
	@Nullable
	static Object getValue(Context ctx, Node node) {
		if (!isConstant(ctx, node)) {
			return null;
		}
		Object knownConstant = ctx.run.cache.getIfPresent(node, CONSTANT);
		if (knownConstant != null) {
			return knownConstant;
		}
		try {
			Object value = ctx.withPolicy(Policy.CONSTANTS).evaluateObject(node).getObjectOrIndeterminate();
			// e.g. 1 / 0 is no constant
			if (value == Value.INDETERMINATE || value == null) {
				return null;
			}
			// the type of a conditional depends on the constants in it, so the effort for nested ones would grow exponentially
			ctx.run.cache.put(node, CONSTANT, value);
			return value;
		} catch (NodeException e) {
			// the evaluation of the expression reports the error
			return null;
		}
	}

	/**
	 * Returns the value of a final variable with an initializer, or {@code null} if it is no constant variable
	 */
	@Nullable
	static Object getVariableValue(Context ctx, JavaType variableType, Node initializer) {
		Class<?> clazz = variableType.toClass();
		if (clazz == null || !clazz.isPrimitive() && clazz != String.class) {
			return null;
		}
		Object constant = getValue(ctx, initializer);
		return constant != null && NumericOperations.isNumericType(clazz) ? NumericOperations.convert(constant, clazz) : constant;
	}

	/**
	 * Returns whether a constant of type {@code constantType} can be narrowed implicitly to {@code targetType} (JLS 5.2):
	 * {@code byte b = 1;} is valid
	 */
	static boolean isNarrowable(@Nullable Object constant, @Nullable Class<?> constantType, Class<?> targetType) {
		if (constant == null || constantType != int.class && constantType != short.class && constantType != char.class && constantType != byte.class) {
			return false;
		}
		int value = (Integer) NumericOperations.convert(constant, int.class);
		Class<?> primitiveTarget = NumericOperations.unbox(targetType);
		if (primitiveTarget == byte.class)	return Byte.MIN_VALUE <= value && value <= Byte.MAX_VALUE;
		if (primitiveTarget == short.class)	return Short.MIN_VALUE <= value && value <= Short.MAX_VALUE;
		if (primitiveTarget == char.class)	return Character.MIN_VALUE <= value && value <= Character.MAX_VALUE;
		return false;
	}
}
