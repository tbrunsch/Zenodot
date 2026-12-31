package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.List;

/**
 * A statement that tells whether the execution can continue after it. This decides whether the body of a lambda returns a value and where
 * the variables of patterns are visible. The execution can always continue after nodes that do not implement this interface, so a statement
 * of an extension only has to implement it if it always ends with an exception or a jump, or if it contains other statements.
 */
public interface StatementNode extends Node
{
	/**
	 * Returns whether the execution can continue after this statement (JLS 14.22). This may only depend on the syntax.
	 */
	boolean canCompleteNormally();

	/**
	 * Returns whether the execution can continue after {@code statement}, which can be any node
	 */
	static boolean canCompleteNormally(Node statement) {
		return !(statement instanceof StatementNode) || ((StatementNode) statement).canCompleteNormally();
	}

	/**
	 * Returns whether the execution can continue after the last of the statements
	 */
	static boolean canCompleteNormally(List<? extends Node> statements) {
		return statements.stream().allMatch(StatementNode::canCompleteNormally);
	}
}
