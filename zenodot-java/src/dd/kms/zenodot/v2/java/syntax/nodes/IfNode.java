package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.List;

/**
 * {@code if (condition) thenStatement [else elseStatement]}
 */
public final class IfNode extends AbstractNode implements StatementNode
{
	private final Node	condition;
	private final Node	thenStatement;
	@Nullable
	private final Node	elseStatement;

	public IfNode(int start, int end, Node condition, Node thenStatement, @Nullable Node elseStatement) {
		super(start, end);
		this.condition = condition;
		this.thenStatement = thenStatement;
		this.elseStatement = elseStatement;
	}

	public Node getCondition() {
		return condition;
	}

	public Node getThenStatement() {
		return thenStatement;
	}

	@Nullable
	public Node getElseStatement() {
		return elseStatement;
	}

	@Override
	public List<Node> getChildren() {
		return children(condition, thenStatement, elseStatement);
	}

	@Override
	public boolean canCompleteNormally() {
		return elseStatement == null || StatementNode.canCompleteNormally(thenStatement) || StatementNode.canCompleteNormally(elseStatement);
	}
}
