package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.ArgumentList;
import dd.kms.zenodot.v2.core.parselets.NameNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * {@code target.name(arguments)}, {@code target.<typeArguments>name(arguments)} or, without target, {@code name(arguments)}
 */
public final class MethodCallNode extends AbstractNode implements NodeWithArguments
{
	@Nullable
	private final Node			target;
	private final List<Node>	typeArguments;
	private final NameNode		name;
	private final ArgumentList	argumentList;

	public MethodCallNode(int start, int end, @Nullable Node target, List<? extends Node> typeArguments, NameNode name, ArgumentList argumentList) {
		super(start, end);
		this.target = target;
		this.typeArguments = Collections.unmodifiableList(new ArrayList<>(typeArguments));
		this.name = name;
		this.argumentList = argumentList;
	}

	@Nullable
	public Node getTarget() {
		return target;
	}

	/**
	 * The explicit type arguments, empty if there are none
	 */
	public List<Node> getTypeArguments() {
		return typeArguments;
	}

	public NameNode getName() {
		return name;
	}

	public List<Node> getArguments() {
		return argumentList.getArguments();
	}

	@Override
	public ArgumentList getArgumentList() {
		return argumentList;
	}

	@Override
	public List<Node> getChildren() {
		return children(target, typeArguments, name, getArguments());
	}
}
