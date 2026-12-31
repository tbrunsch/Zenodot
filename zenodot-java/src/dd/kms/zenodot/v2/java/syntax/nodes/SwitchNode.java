package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * {@code switch (selector) { cases }} as statement or as expression. All cases either use ":" or "->".
 */
public final class SwitchNode extends AbstractNode implements StatementNode
{
	private final Node					selector;
	private final List<SwitchCaseNode>	cases;
	private final boolean				expression;

	public SwitchNode(int start, int end, Node selector, List<SwitchCaseNode> cases, boolean expression) {
		super(start, end);
		this.selector = selector;
		this.cases = Collections.unmodifiableList(new ArrayList<>(cases));
		this.expression = expression;
	}

	public Node getSelector() {
		return selector;
	}

	public List<SwitchCaseNode> getCases() {
		return cases;
	}

	/**
	 * Returns whether this is a switch expression, which yields a value, rather than a switch statement
	 */
	public boolean isExpression() {
		return expression;
	}

	@Override
	public List<Node> getChildren() {
		return children(selector, cases);
	}

	@Override
	public boolean canCompleteNormally() {
		if (cases.stream().noneMatch(SwitchCaseNode::isDefault) || cases.stream().flatMap(switchCase -> switchCase.getStatements().stream()).anyMatch(Jumps::containsBreak)) {
			return true;
		}
		// with ":", all cases but the last one continue with the next case
		return cases.get(0).isArrow()
			? cases.stream().anyMatch(switchCase -> StatementNode.canCompleteNormally(switchCase.getStatements()))
			: StatementNode.canCompleteNormally(cases.get(cases.size() - 1).getStatements());
	}
}
