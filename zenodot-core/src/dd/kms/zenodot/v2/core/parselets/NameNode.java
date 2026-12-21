package dd.kms.zenodot.v2.core.parselets;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.Collections;
import java.util.List;

/**
 * A simple name. An empty name marks a missing identifier, e.g. after {@code a.}. The parser has reported
 * an error for it, and code completion suggests names there.
 */
public final class NameNode extends AbstractNode
{
	private final String	name;

	public NameNode(int start, int end, String name) {
		super(start, end);
		this.name = name;
	}

	public String getName() {
		return name;
	}

	public boolean isEmpty() {
		return name.isEmpty();
	}

	@Override
	public List<Node> getChildren() {
		return Collections.emptyList();
	}

	@Override
	public String toString() {
		return "Name '" + name + "'";
	}
}
