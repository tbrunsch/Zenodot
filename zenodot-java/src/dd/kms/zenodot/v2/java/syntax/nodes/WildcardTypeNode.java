package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.List;

/**
 * A type argument {@code ?}, {@code ? extends T} or {@code ? super T}
 */
public final class WildcardTypeNode extends AbstractNode
{
	@Nullable
	private final TypeNode	bound;
	private final boolean	lowerBound;

	/**
	 * @param lowerBound	whether the bound is a lower bound ({@code super})
	 */
	public WildcardTypeNode(int start, int end, @Nullable TypeNode bound, boolean lowerBound) {
		super(start, end);
		this.bound = bound;
		this.lowerBound = lowerBound;
	}

	@Nullable
	public TypeNode getBound() {
		return bound;
	}

	public boolean isLowerBound() {
		return lowerBound;
	}

	@Override
	public List<Node> getChildren() {
		return children(bound);
	}
}
