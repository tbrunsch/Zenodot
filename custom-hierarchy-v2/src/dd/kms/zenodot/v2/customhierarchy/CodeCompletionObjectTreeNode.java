package dd.kms.zenodot.v2.customhierarchy;

import dd.kms.zenodot.v2.java.api.completion.SimpleCodeCompletion;
import dd.kms.zenodot.v2.java.api.matching.MatchRating;
import dd.kms.zenodot.v2.java.api.result.CodeCompletionType;

import java.util.Objects;

/**
 * Completion of the name of a node of the custom hierarchy
 */
public final class CodeCompletionObjectTreeNode extends SimpleCodeCompletion
{
	public static final CodeCompletionType	OBJECT_TREE_NODE	= CodeCompletionType.register("Object Tree Node");

	private final ObjectTreeNode	node;

	public CodeCompletionObjectTreeNode(ObjectTreeNode node, int insertionBegin, int insertionEnd, MatchRating rating) {
		super(OBJECT_TREE_NODE, node.getName(), insertionBegin, insertionEnd, rating);
		this.node = node;
	}

	public ObjectTreeNode getObjectTreeNode() {
		return node;
	}

	@Override
	public boolean equals(Object o) {
		return super.equals(o) && Objects.equals(node, ((CodeCompletionObjectTreeNode) o).node);
	}

	@Override
	public int hashCode() {
		return Objects.hash(super.hashCode(), node);
	}
}
