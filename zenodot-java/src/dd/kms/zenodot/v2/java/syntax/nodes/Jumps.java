package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.ExpressionStatementNode;
import dd.kms.zenodot.v2.core.parselets.LiteralNode;
import dd.kms.zenodot.v2.core.parselets.ParenthesizedNode;

/**
 * Finds the jumps in the body of a statement that decide whether the execution can continue after it
 */
public final class Jumps
{
	/**
	 * Returns whether {@code node} contains a {@code break} that leaves the enclosing statement
	 */
	public static boolean containsBreak(Node node) {
		if (node instanceof BreakNode) {
			return true;
		}
		return !(node instanceof SwitchNode) && !isLoopOrExpression(node) && node.getChildren().stream().anyMatch(Jumps::containsBreak);
	}

	/**
	 * Returns whether {@code node} contains a {@code continue} for the enclosing loop
	 */
	static boolean containsContinue(Node node) {
		if (node instanceof ContinueNode) {
			return true;
		}
		return !isLoopOrExpression(node) && node.getChildren().stream().anyMatch(Jumps::containsContinue);
	}

	private static boolean isLoopOrExpression(Node node) {
		return node instanceof LoopNode || node instanceof ExpressionStatementNode;
	}

	/**
	 * Returns whether the condition of a loop is the literal {@code true}
	 */
	static boolean isTrue(@Nullable Node condition) {
		Node node = condition;
		while (node instanceof ParenthesizedNode) {
			node = ((ParenthesizedNode) node).getExpression();
		}
		return node instanceof LiteralNode && Boolean.TRUE.equals(((LiteralNode) node).getValue());
	}

	private Jumps() {}
}
