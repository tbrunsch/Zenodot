package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.ArgumentList;

import java.util.Collections;
import java.util.List;

/**
 * {@code new Type(arguments)}
 */
public final class NewObjectNode extends AbstractNode implements NodeWithArguments
{
	private final TypeNode		type;
	@Nullable
	private final ArgumentList	argumentList;

	/**
	 * @param argumentList	{@code null} if it is missing in the text, which is a syntax error
	 */
	public NewObjectNode(int start, int end, TypeNode type, @Nullable ArgumentList argumentList) {
		super(start, end);
		this.type = type;
		this.argumentList = argumentList;
	}

	public TypeNode getType() {
		return type;
	}

	public List<Node> getArguments() {
		return argumentList == null ? Collections.emptyList() : argumentList.getArguments();
	}

	@Override
	@Nullable
	public ArgumentList getArgumentList() {
		return argumentList;
	}

	@Override
	public List<Node> getChildren() {
		return children(type, getArguments());
	}
}
