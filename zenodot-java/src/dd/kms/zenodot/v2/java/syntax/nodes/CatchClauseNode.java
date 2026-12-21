package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * {@code catch (Type1 | ... | TypeN name) body}
 */
public final class CatchClauseNode extends AbstractNode
{
	private final List<TypeNode>	types;
	private final NameNode	name;
	private final BlockNode	body;

	public CatchClauseNode(int start, int end, List<TypeNode> types, NameNode name, BlockNode body) {
		super(start, end);
		this.types = Collections.unmodifiableList(new ArrayList<>(types));
		this.name = name;
		this.body = body;
	}

	public List<TypeNode> getTypes() {
		return types;
	}

	public NameNode getName() {
		return name;
	}

	public BlockNode getBody() {
		return body;
	}

	@Override
	public List<Node> getChildren() {
		return children(types, name, body);
	}
}
