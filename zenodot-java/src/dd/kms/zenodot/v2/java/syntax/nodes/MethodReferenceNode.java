package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * {@code target::name}, {@code target::<typeArguments>name} or {@code target::new}. The target is an expression, a (qualified) name
 * of a type, or a {@link TypeNode} for array types like {@code int[]} and types with type arguments like {@code List<String>}. The keyword {@code new} is kept as name node so that code
 * completion can work on it.
 */
public final class MethodReferenceNode extends AbstractNode
{
	public static final String	CONSTRUCTOR_NAME	= "new";

	private final Node			target;
	private final List<Node>	typeArguments;
	private final NameNode		name;

	public MethodReferenceNode(int start, int end, Node target, List<? extends Node> typeArguments, NameNode name) {
		super(start, end);
		this.target = target;
		this.typeArguments = Collections.unmodifiableList(new ArrayList<>(typeArguments));
		this.name = name;
	}

	public Node getTarget() {
		return target;
	}

	/**
	 * The explicit type arguments of the referenced method, empty if there are none
	 */
	public List<Node> getTypeArguments() {
		return typeArguments;
	}

	public NameNode getName() {
		return name;
	}

	public boolean isConstructorReference() {
		return CONSTRUCTOR_NAME.equals(name.getName());
	}

	@Override
	public List<Node> getChildren() {
		return children(target, typeArguments, name);
	}
}
