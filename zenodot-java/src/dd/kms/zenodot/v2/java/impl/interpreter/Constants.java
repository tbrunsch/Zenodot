package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.operators.BinaryOperationNode;
import dd.kms.zenodot.v2.core.operators.NumericOperations;
import dd.kms.zenodot.v2.core.operators.UnaryOperationNode;
import dd.kms.zenodot.v2.core.parselets.LiteralNode;
import dd.kms.zenodot.v2.core.parselets.ParenthesizedNode;
import dd.kms.zenodot.v2.java.api.eval.NodeException;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.syntax.JavaGrammar;
import dd.kms.zenodot.v2.java.syntax.nodes.CastNode;
import dd.kms.zenodot.v2.java.syntax.nodes.TypeNode;

/**
 * Constant expressions (JLS 15.29): literals and the operators and casts applied to them. Java also knows constant
 * variables and constant conditional expressions, which are not considered here.<br>
 * <br>
 * The value of a constant matters for the rules of Java even where only types are determined, e.g. in
 * {@code byte b = -1;}.
 */
final class Constants
{
	static boolean isConstant(Node node) {
		if (node instanceof LiteralNode) {
			return ((LiteralNode) node).getValue() != null;
		}
		if (node instanceof ParenthesizedNode) {
			return isConstant(((ParenthesizedNode) node).getExpression());
		}
		if (node instanceof UnaryOperationNode) {
			UnaryOperationNode unaryNode = (UnaryOperationNode) node;
			String operator = unaryNode.getOperator();
			return !operator.equals("++") && !operator.equals("--") && isConstant(unaryNode.getOperand());
		}
		if (node instanceof BinaryOperationNode) {
			BinaryOperationNode binaryNode = (BinaryOperationNode) node;
			return !JavaGrammar.ASSIGNMENT_OPERATORS.contains(binaryNode.getOperator()) && isConstant(binaryNode.getLeft()) && isConstant(binaryNode.getRight());
		}
		if (node instanceof CastNode) {
			CastNode castNode = (CastNode) node;
			return isPrimitiveOrString(castNode.getType()) && isConstant(castNode.getOperand());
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
		if (!isConstant(node)) {
			return null;
		}
		try {
			Object value = ctx.withPolicy(Policy.CONSTANTS).evaluateObject(node).getObjectOrIndeterminate();
			// e.g. 1 / 0 is no constant
			return value == Value.INDETERMINATE ? null : value;
		} catch (NodeException e) {
			// the evaluation of the expression reports the error
			return null;
		}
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
