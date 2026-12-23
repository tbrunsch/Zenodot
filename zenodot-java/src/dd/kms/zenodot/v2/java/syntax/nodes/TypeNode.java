package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A type as written in the source: a (possibly qualified) name or a primitive type, optional type arguments (each a {@link TypeNode} or a {@link WildcardTypeNode}) and array dimensions
 */
public final class TypeNode extends AbstractNode
{
	private final List<NameNode>	nameParts;
	private final List<Node>		typeArguments;
	private final int				dimensions;
	private final boolean			diamond;

	public TypeNode(int start, int end, List<NameNode> nameParts, List<? extends Node> typeArguments, int dimensions) {
		this(start, end, nameParts, typeArguments, dimensions, false);
	}

	/**
	 * @param diamond	whether the type ends with the diamond operator, e.g. {@code ArrayList<>}
	 */
	public TypeNode(int start, int end, List<NameNode> nameParts, List<? extends Node> typeArguments, int dimensions, boolean diamond) {
		super(start, end);
		this.nameParts = Collections.unmodifiableList(new ArrayList<>(nameParts));
		this.typeArguments = Collections.unmodifiableList(new ArrayList<>(typeArguments));
		this.dimensions = dimensions;
		this.diamond = diamond;
	}

	public List<NameNode> getNameParts() {
		return nameParts;
	}

	public List<Node> getTypeArguments() {
		return typeArguments;
	}

	public int getDimensions() {
		return dimensions;
	}

	public boolean isDiamond() {
		return diamond;
	}

	@Override
	public List<Node> getChildren() {
		return children(nameParts, typeArguments);
	}
}
