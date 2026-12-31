package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * {@code for (initializers; condition; updates) body}
 */
public final class ForNode extends AbstractNode implements LoopNode
{
	private final List<Node>	initializers;
	@Nullable
	private final Node	condition;
	private final List<Node>	updates;
	private final Node	body;

	public ForNode(int start, int end, List<Node> initializers, @Nullable Node condition, List<Node> updates, Node body) {
		super(start, end);
		this.initializers = Collections.unmodifiableList(new ArrayList<>(initializers));
		this.condition = condition;
		this.updates = Collections.unmodifiableList(new ArrayList<>(updates));
		this.body = body;
	}

	public List<Node> getInitializers() {
		return initializers;
	}

	@Nullable
	public Node getCondition() {
		return condition;
	}

	public List<Node> getUpdates() {
		return updates;
	}

	@Override
	public Node getBody() {
		return body;
	}

	@Override
	public List<Node> getChildren() {
		return children(initializers, condition, updates, body);
	}

	@Override
	public boolean canCompleteNormally() {
		return condition != null && !Jumps.isTrue(condition) || Jumps.containsBreak(body);
	}
}
