package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.List;

/**
 * {@code return [expression];}
 */
public final class ReturnNode extends AbstractNode implements StatementNode
{
	@Nullable
	private final Node	expression;

	public ReturnNode(int start, int end, @Nullable Node expression) {
		super(start, end);
		this.expression = expression;
	}

	@Nullable
	public Node getExpression() {
		return expression;
	}

	@Override
	public List<Node> getChildren() {
		return children(expression);
	}

	@Override
	public boolean canCompleteNormally() {
		return false;
	}
}
