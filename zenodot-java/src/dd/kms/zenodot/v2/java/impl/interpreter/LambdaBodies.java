package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.java.syntax.JavaGrammar;
import dd.kms.zenodot.v2.java.syntax.nodes.BlockNode;
import dd.kms.zenodot.v2.java.syntax.nodes.LambdaNode;
import dd.kms.zenodot.v2.java.syntax.nodes.ReturnNode;
import dd.kms.zenodot.v2.java.syntax.nodes.StatementNode;

import java.util.function.Predicate;

/**
 * Whether the body of a lambda fits a functional method with or without a result (JLS 15.27.2). This only depends on the
 * syntax, so it selects overloads like {@code submit(Runnable)} and {@code submit(Callable)} before any type is known.
 */
final class LambdaBodies
{
	/**
	 * Returns whether the body fits a functional method that returns {@code void}
	 */
	static boolean isVoidCompatible(LambdaNode lambda) {
		Node body = lambda.getBody();
		return body instanceof BlockNode
			? !containsReturn(body, returnNode -> returnNode.getExpression() != null)
			: JavaGrammar.isStatementExpression(body);
	}

	/**
	 * Returns whether the body fits a functional method that returns a value
	 */
	static boolean isValueCompatible(LambdaNode lambda) {
		Node body = lambda.getBody();
		return !(body instanceof BlockNode) || !containsReturn(body, returnNode -> returnNode.getExpression() == null) && !StatementNode.canCompleteNormally(body);
	}

	private static boolean containsReturn(Node node, Predicate<ReturnNode> predicate) {
		if (node instanceof LambdaNode) {
			return false;
		}
		return node instanceof ReturnNode && predicate.test((ReturnNode) node)
			|| node.getChildren().stream().anyMatch(child -> containsReturn(child, predicate));
	}
}
