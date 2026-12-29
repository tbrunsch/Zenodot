package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.ArgumentList;
import dd.kms.zenodot.v2.java.api.eval.EvaluationContext;

/**
 * A call of a method or constructor. {@link dd.kms.zenodot.v2.java.api.JavaParser#getExecutableArgumentInfo(String, int)} only
 * considers nodes that implement this interface. The node of an extension must do so as well, and its handler must pass the node
 * and its arguments to {@link EvaluationContext#accessMember}.
 */
public interface NodeWithArguments extends Node
{
	/**
	 * Returns {@code null} if there is no argument list, e.g. because the node can also be a field access
	 */
	@Nullable
	ArgumentList getArgumentList();
}
