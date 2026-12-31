package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.List;

/**
 * {@code synchronized (lock) body}
 */
public final class SynchronizedNode extends AbstractNode implements StatementNode
{
	private final Node		lock;
	private final BlockNode	body;

	public SynchronizedNode(int start, int end, Node lock, BlockNode body) {
		super(start, end);
		this.lock = lock;
		this.body = body;
	}

	public Node getLock() {
		return lock;
	}

	public BlockNode getBody() {
		return body;
	}

	@Override
	public List<Node> getChildren() {
		return children(lock, body);
	}

	@Override
	public boolean canCompleteNormally() {
		return StatementNode.canCompleteNormally(body);
	}
}
