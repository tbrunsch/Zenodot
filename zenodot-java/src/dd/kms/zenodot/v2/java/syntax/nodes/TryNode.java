package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * {@code try body catchClauses [finally finallyBlock]}
 */
public final class TryNode extends AbstractNode
{
	private final BlockNode	body;
	private final List<CatchClauseNode>	catchClauses;
	@Nullable
	private final BlockNode	finallyBlock;

	public TryNode(int start, int end, BlockNode body, List<CatchClauseNode> catchClauses, @Nullable BlockNode finallyBlock) {
		super(start, end);
		this.body = body;
		this.catchClauses = Collections.unmodifiableList(new ArrayList<>(catchClauses));
		this.finallyBlock = finallyBlock;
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
		return children(body, catchClauses, finallyBlock);
	}
}
