package dd.kms.zenodot.v2.core.operators;

import dd.kms.zenodot.v2.core.grammar.InfixParselet;
import dd.kms.zenodot.v2.core.grammar.PrefixParselet;
import dd.kms.zenodot.v2.core.nodes.Node;

/**
 * Parselets for operators. The core has no built-in concept of operators: an operator is a parselet with
 * a binding power.<br>
 * <br>
 * Example: {@code a - b - c * d} with {@code -} registered with binding power 10 (left-associative) and
 * {@code *} with 20 yields {@code (a - b) - (c * d)}.
 */
public final class OperatorParselets
{
	/**
	 * Left-associative binary operator: {@code a - b - c} means {@code (a - b) - c}
	 */
	public static InfixParselet binary() {
		return (parser, left, token, bindingPower) -> {
			Node right = parser.parseExpression(bindingPower);
			return new BinaryOperationNode(left.getStart(), Math.max(right.getEnd(), token.getEnd()), token.getText(), left, right);
		};
	}

	/**
	 * Right-associative binary operator: {@code a = b = c} means {@code a = (b = c)}
	 */
	public static InfixParselet binaryRightAssociative() {
		return (parser, left, token, bindingPower) -> {
			Node right = parser.parseExpression(bindingPower - 1);
			return new BinaryOperationNode(left.getStart(), Math.max(right.getEnd(), token.getEnd()), token.getText(), left, right);
		};
	}

	/**
	 * Prefix operator whose operand is parsed with {@code operandBindingPower}. Use the binding power of the
	 * strongest binary operator, so that {@code -a * b} means {@code (-a) * b}.
	 */
	public static PrefixParselet prefix(int operandBindingPower) {
		return (parser, token) -> {
			Node operand = parser.parseExpression(operandBindingPower);
			return new UnaryOperationNode(token.getStart(), Math.max(operand.getEnd(), token.getEnd()), token.getText(), operand, false);
		};
	}

	/**
	 * Postfix operator such as {@code x++}
	 */
	public static InfixParselet postfix() {
		return (parser, left, token, bindingPower) -> new UnaryOperationNode(left.getStart(), token.getEnd(), token.getText(), left, true);
	}
}
