package dd.kms.zenodot.v2.core.nodes;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Utility methods for syntax trees
 */
public final class Nodes
{
	/**
	 * Returns the nodes that contain {@code position}, from the root to the innermost node. A node
	 * contains a position if {@code start <= position <= end}, so the caret directly after a name is
	 * still on that name. If two siblings contain the position (one ends where the next one starts), then
	 * the later sibling is chosen if it is not empty, because the caret is at its beginning.
	 */
	public static List<Node> getPathAt(Node root, int position) {
		List<Node> path = new ArrayList<>();
		if (!contains(root, position)) {
			return path;
		}
		Node current = root;
		while (current != null) {
			path.add(current);
			Node next = null;
			for (Node child : current.getChildren()) {
				if (contains(child, position)) {
					if (next == null || child.getStart() == position && child.getEnd() > position) {
						next = child;
					}
				}
			}
			current = next;
		}
		return path;
	}

	public static boolean contains(Node node, int position) {
		return node.getStart() <= position && position <= node.getEnd();
	}

	/**
	 * Visits all nodes of the tree in pre-order
	 */
	public static void visit(Node root, Consumer<Node> visitor) {
		visitor.accept(root);
		for (Node child : root.getChildren()) {
			visit(child, visitor);
		}
	}

	/**
	 * Returns the source text of the node
	 */
	public static String getText(Node node, String text) {
		return text.substring(node.getStart(), node.getEnd());
	}

	/**
	 * Returns a multi-line description of the tree for debugging
	 */
	public static String describe(Node root, String text) {
		StringBuilder builder = new StringBuilder();
		describe(root, text, "", builder);
		return builder.toString();
	}

	private static void describe(Node node, String text, String indentation, StringBuilder builder) {
		builder.append(indentation).append(node.getClass().getSimpleName())
			.append(" '").append(getText(node, text)).append("'\n");
		for (Node child : node.getChildren()) {
			describe(child, text, indentation + "  ", builder);
		}
	}
}
