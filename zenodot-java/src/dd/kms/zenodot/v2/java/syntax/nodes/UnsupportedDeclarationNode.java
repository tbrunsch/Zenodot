package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.Collections;
import java.util.List;

/**
 * A declaration that is valid in Java, but not supported in scripts, e.g. a class. The parser has reported it and
 * skipped its body.
 */
public final class UnsupportedDeclarationNode extends AbstractNode
{
	public UnsupportedDeclarationNode(int start, int end) {
		super(start, end);
	}

	@Override
	public List<Node> getChildren() {
		return Collections.emptyList();
	}
}
