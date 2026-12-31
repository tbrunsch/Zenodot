package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.operators.BinaryOperationNode;
import dd.kms.zenodot.v2.core.operators.UnaryOperationNode;
import dd.kms.zenodot.v2.core.parselets.ParenthesizedNode;
import dd.kms.zenodot.v2.java.syntax.nodes.InstanceOfNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The variables of the patterns in conditions, e.g. {@code s} in {@code o instanceof String s}. Where such a variable is visible
 * only depends on the syntax (JLS 6.3): in {@code if (!(o instanceof String s)) { return; }}, it is visible after the statement,
 * because the condition is false there.<br>
 * <br>
 * {@code instanceof} creates the variable. The statement or operator the condition belongs to declares it in the scopes in which
 * it is visible, see {@link Context#withPatternVariables} and {@link Context#declarePatternVariables}. In the meantime, it is kept
 * here. Each execution of the script, a method or a lambda has its own instance.
 */
final class PatternVariables
{
	/**
	 * Created when it is needed, because most scripts have no patterns
	 */
	@Nullable
	private Map<InstanceOfNode, LocalVariable>	variables;

	void put(InstanceOfNode node, LocalVariable variable) {
		if (variables == null) {
			variables = new IdentityHashMap<>();
		}
		variables.put(node, variable);
	}

	/**
	 * Returns {@code null} if the pattern has not been evaluated, e.g. because an operand has been skipped
	 */
	@Nullable
	LocalVariable get(InstanceOfNode node) {
		return variables == null ? null : variables.get(node);
	}

	/**
	 * Returns the patterns that match whenever {@code condition} has the given value
	 */
	static List<InstanceOfNode> getMatchingPatterns(Node condition, boolean value) {
		if (condition instanceof ParenthesizedNode) {
			return getMatchingPatterns(((ParenthesizedNode) condition).getExpression(), value);
		}
		if (condition instanceof InstanceOfNode) {
			return value && ((InstanceOfNode) condition).getVariable() != null ? Collections.singletonList((InstanceOfNode) condition) : Collections.emptyList();
		}
		if (condition instanceof UnaryOperationNode && ((UnaryOperationNode) condition).getOperator().equals("!")) {
			return getMatchingPatterns(((UnaryOperationNode) condition).getOperand(), !value);
		}
		if (!(condition instanceof BinaryOperationNode)) {
			return Collections.emptyList();
		}
		BinaryOperationNode operation = (BinaryOperationNode) condition;
		if (!operation.getOperator().equals(value ? "&&" : "||")) {
			return Collections.emptyList();
		}
		// only then, both operands have this value as well
		List<InstanceOfNode> leftPatterns = getMatchingPatterns(operation.getLeft(), value);
		List<InstanceOfNode> rightPatterns = getMatchingPatterns(operation.getRight(), value);
		if (leftPatterns.isEmpty() || rightPatterns.isEmpty()) {
			return leftPatterns.isEmpty() ? rightPatterns : leftPatterns;
		}
		List<InstanceOfNode> patterns = new ArrayList<>(leftPatterns);
		patterns.addAll(rightPatterns);
		return patterns;
	}
}
