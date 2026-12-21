package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;

import java.util.List;

/**
 * {@code Type.class}. The keyword {@code class} is kept as name node so that code completion can work on it.
 */
public final class ClassLiteralNode extends AbstractNode
{
	private final TypeNode	type;
	private final NameNode	classKeyword;

	public ClassLiteralNode(int start, int end, TypeNode type, NameNode classKeyword) {
		super(start, end);
		this.type = type;
		this.classKeyword = classKeyword;
	}

	public TypeNode getType() {
		return type;
	}

	public NameNode getClassKeyword() {
		return classKeyword;
	}

	@Override
	public List<Node> getChildren() {
		return children(type, classKeyword);
	}
}
