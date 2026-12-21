package dd.kms.zenodot.v2.core.nodes;

import java.util.List;

/**
 * A node of the syntax tree. Each node kind is one immutable class. A node only describes syntax: results
 * of the resolution (which field, method or type a name refers to) are not stored in the node.
 */
public interface Node
{
	/**
	 * Position of the first character of the node in the text (inclusive)
	 */
	int getStart();

	/**
	 * Position after the last character of the node in the text (exclusive)
	 */
	int getEnd();

	/**
	 * All child nodes in source order. Missing optional parts are not contained.
	 */
	List<Node> getChildren();
}
