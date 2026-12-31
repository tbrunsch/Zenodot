package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * {@code { statements }}
 */
public final class BlockNode extends AbstractNode implements StatementNode
{
	private final List<Node>	statements;

	public BlockNode(int start, int end, List<Node> statements) {
		super(start, end);
		this.statements = Collections.unmodifiableList(new ArrayList<>(statements));
	}

	public List<Node> getStatements() {
		return statements;
	}

	@Override
	public List<Node> getChildren() {
		return children(statements);
	}

	@Override
	public boolean canCompleteNormally() {
		return StatementNode.canCompleteNormally(statements);
	}
}
