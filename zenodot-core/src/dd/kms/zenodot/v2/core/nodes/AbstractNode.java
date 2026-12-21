package dd.kms.zenodot.v2.core.nodes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Base class for nodes that stores the source range
 */
public abstract class AbstractNode implements Node
{
	private final int	start;
	private final int	end;

	protected AbstractNode(int start, int end) {
		if (end < start) {
			throw new IllegalArgumentException("Invalid range [" + start + ", " + end + ")");
		}
		this.start = start;
		this.end = end;
	}

	@Override
	public final int getStart() {
		return start;
	}

	@Override
	public final int getEnd() {
		return end;
	}

	/**
	 * Collects the non-null children. Each child can be a {@link Node} or a {@link List} of nodes.
	 */
	protected static List<Node> children(Object... children) {
		List<Node> result = new ArrayList<>();
		for (Object child : children) {
			if (child instanceof Node) {
				result.add((Node) child);
			} else if (child instanceof List) {
				for (Object element : (List<?>) child) {
					if (element instanceof Node) {
						result.add((Node) element);
					}
				}
			} else if (child != null) {
				throw new IllegalArgumentException("Unexpected child of type " + child.getClass());
			}
		}
		return Collections.unmodifiableList(result);
	}

	@Override
	public String toString() {
		return getClass().getSimpleName() + "[" + start + ", " + end + ")";
	}
}
