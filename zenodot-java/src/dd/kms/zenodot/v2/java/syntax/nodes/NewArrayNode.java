package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * {@code new Type[d1]...[dn][]...[]} or {@code new Type[]...[] { ... }}. The element type has no dimensions; {@code dimensions} is the total number of dimensions.
 */
public final class NewArrayNode extends AbstractNode
{
	private final TypeNode	elementType;
	private final List<Node>	dimensionExpressions;
	private final int	dimensions;
	@Nullable
	private final ArrayInitializerNode	initializer;

	public NewArrayNode(int start, int end, TypeNode elementType, List<Node> dimensionExpressions, int dimensions, @Nullable ArrayInitializerNode initializer) {
		super(start, end);
		this.elementType = elementType;
		this.dimensionExpressions = Collections.unmodifiableList(new ArrayList<>(dimensionExpressions));
		this.dimensions = dimensions;
		this.initializer = initializer;
	}

	public TypeNode getElementType() {
		return elementType;
	}

	public List<Node> getDimensionExpressions() {
		return dimensionExpressions;
	}

	public int getDimensions() {
		return dimensions;
	}

	@Nullable
	public ArrayInitializerNode getInitializer() {
		return initializer;
	}

	@Override
	public List<Node> getChildren() {
		return children(elementType, dimensionExpressions, initializer);
	}
}
