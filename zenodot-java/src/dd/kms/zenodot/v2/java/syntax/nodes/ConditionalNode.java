package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.List;

/**
 * {@code condition ? thenExpression : elseExpression}
 */
public final class ConditionalNode extends AbstractNode
{
	private final Node	condition;
	private final Node	thenExpression;
	private final Node	elseExpression;

	public ConditionalNode(int start, int end, Node condition, Node thenExpression, Node elseExpression) {
		super(start, end);
		this.condition = condition;
		this.thenExpression = thenExpression;
		this.elseExpression = elseExpression;
	}

	public Node getCondition() {
		return condition;
	}

	public Node getThenExpression() {
		return thenExpression;
	}

	public Node getElseExpression() {
		return elseExpression;
	}

	@Override
	public List<Node> getChildren() {
		return children(condition, thenExpression, elseExpression);
	}
}
