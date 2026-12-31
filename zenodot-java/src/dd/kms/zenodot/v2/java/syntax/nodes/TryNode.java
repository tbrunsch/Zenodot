package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * {@code try [(resources)] body catchClauses [finally finallyBlock]}
 */
public final class TryNode extends AbstractNode implements StatementNode
{
	private final List<Node>	resources;
	private final BlockNode	body;
	private final List<CatchClauseNode>	catchClauses;
	@Nullable
	private final BlockNode	finallyBlock;

	public TryNode(int start, int end, List<? extends Node> resources, BlockNode body, List<CatchClauseNode> catchClauses, @Nullable BlockNode finallyBlock) {
		super(start, end);
		this.resources = Collections.unmodifiableList(new ArrayList<>(resources));
		this.body = body;
		this.catchClauses = Collections.unmodifiableList(new ArrayList<>(catchClauses));
		this.finallyBlock = finallyBlock;
	}

	/**
	 * Each resource is a {@link LocalVariableDeclarationNode} with one variable or an expression that denotes a variable
	 */
	public List<Node> getResources() {
		return resources;
	}

	public BlockNode getBody() {
		return body;
	}

	public List<CatchClauseNode> getCatchClauses() {
		return catchClauses;
	}

	@Nullable
	public BlockNode getFinallyBlock() {
		return finallyBlock;
	}

	@Override
	public List<Node> getChildren() {
		return children(resources, body, catchClauses, finallyBlock);
	}

	@Override
	public boolean canCompleteNormally() {
		if (finallyBlock != null && !StatementNode.canCompleteNormally(finallyBlock)) {
			return false;
		}
		return StatementNode.canCompleteNormally(body) || catchClauses.stream().anyMatch(catchClause -> StatementNode.canCompleteNormally(catchClause.getBody()));
	}
}
