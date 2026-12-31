package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.ExpressionStatementNode;
import dd.kms.zenodot.v2.core.parselets.LiteralNode;
import dd.kms.zenodot.v2.core.parselets.ParenthesizedNode;
import dd.kms.zenodot.v2.java.syntax.JavaGrammar;
import dd.kms.zenodot.v2.java.syntax.nodes.*;

import java.util.List;
import java.util.function.Predicate;

/**
 * Whether the body of a lambda fits a functional method with or without a result (JLS 15.27.2). This only depends on the
 * syntax, so it selects overloads like {@code submit(Runnable)} and {@code submit(Callable)} before any type is known. The rules
 * for the end of a statement also decide where the variables of patterns are visible.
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
		return !(body instanceof BlockNode) || !containsReturn(body, returnNode -> returnNode.getExpression() == null) && !canCompleteNormally(body);
	}

	private static boolean containsReturn(Node node, Predicate<ReturnNode> predicate) {
		if (node instanceof LambdaNode) {
			return false;
		}
		return node instanceof ReturnNode && predicate.test((ReturnNode) node)
			|| node.getChildren().stream().anyMatch(child -> containsReturn(child, predicate));
	}

	/**
	 * Returns whether the execution can continue after the statement (JLS 14.22). Statements of extensions can.
	 */
	static boolean canCompleteNormally(Node statement) {
		if (statement instanceof BlockNode) {
			return canCompleteNormally(((BlockNode) statement).getStatements());
		}
		if (statement instanceof ReturnNode || statement instanceof ThrowNode || statement instanceof BreakNode || statement instanceof ContinueNode || statement instanceof YieldNode) {
			return false;
		}
		if (statement instanceof IfNode) {
			IfNode ifNode = (IfNode) statement;
			return ifNode.getElseStatement() == null || canCompleteNormally(ifNode.getThenStatement()) || canCompleteNormally(ifNode.getElseStatement());
		}
		if (statement instanceof WhileNode) {
			WhileNode whileNode = (WhileNode) statement;
			return !isTrue(whileNode.getCondition()) || containsBreak(whileNode.getBody());
		}
		if (statement instanceof DoWhileNode) {
			DoWhileNode doWhileNode = (DoWhileNode) statement;
			return !isTrue(doWhileNode.getCondition()) && (canCompleteNormally(doWhileNode.getBody()) || containsContinue(doWhileNode.getBody()))
				|| containsBreak(doWhileNode.getBody());
		}
		if (statement instanceof ForNode) {
			ForNode forNode = (ForNode) statement;
			return forNode.getCondition() != null && !isTrue(forNode.getCondition()) || containsBreak(forNode.getBody());
		}
		if (statement instanceof SynchronizedNode) {
			return canCompleteNormally(((SynchronizedNode) statement).getBody());
		}
		if (statement instanceof TryNode) {
			TryNode tryNode = (TryNode) statement;
			if (tryNode.getFinallyBlock() != null && !canCompleteNormally(tryNode.getFinallyBlock())) {
				return false;
			}
			return canCompleteNormally(tryNode.getBody()) || tryNode.getCatchClauses().stream().anyMatch(catchClause -> canCompleteNormally(catchClause.getBody()));
		}
		return !(statement instanceof SwitchNode) || canSwitchCompleteNormally((SwitchNode) statement);
	}

	private static boolean canCompleteNormally(List<Node> statements) {
		return statements.stream().allMatch(LambdaBodies::canCompleteNormally);
	}

	private static boolean canSwitchCompleteNormally(SwitchNode node) {
		List<SwitchCaseNode> cases = node.getCases();
		if (cases.stream().noneMatch(SwitchCaseNode::isDefault) || cases.stream().flatMap(switchCase -> switchCase.getStatements().stream()).anyMatch(LambdaBodies::containsBreak)) {
			return true;
		}
		// with ":", all cases but the last one continue with the next case
		return cases.get(0).isArrow()
			? cases.stream().anyMatch(switchCase -> canCompleteNormally(switchCase.getStatements()))
			: canCompleteNormally(cases.get(cases.size() - 1).getStatements());
	}

	private static boolean isTrue(@Nullable Node condition) {
		Node node = condition;
		while (node instanceof ParenthesizedNode) {
			node = ((ParenthesizedNode) node).getExpression();
		}
		return node instanceof LiteralNode && Boolean.TRUE.equals(((LiteralNode) node).getValue());
	}

	/**
	 * Returns whether the statement contains a {@code break} that leaves the enclosing statement
	 */
	static boolean containsBreak(Node node) {
		if (node instanceof BreakNode) {
			return true;
		}
		return !(node instanceof SwitchNode) && !isLoopOrExpression(node) && node.getChildren().stream().anyMatch(LambdaBodies::containsBreak);
	}

	private static boolean containsContinue(Node node) {
		if (node instanceof ContinueNode) {
			return true;
		}
		return !isLoopOrExpression(node) && node.getChildren().stream().anyMatch(LambdaBodies::containsContinue);
	}

	private static boolean isLoopOrExpression(Node node) {
		return node instanceof WhileNode || node instanceof DoWhileNode || node instanceof ForNode || node instanceof ForEachNode || node instanceof ExpressionStatementNode;
	}
}
