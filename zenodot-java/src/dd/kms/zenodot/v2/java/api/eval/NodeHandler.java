package dd.kms.zenodot.v2.java.api.eval;

import dd.kms.zenodot.v2.core.nodes.Node;

/**
 * Resolves and evaluates nodes of one kind. Register handlers with
 * {@link dd.kms.zenodot.v2.java.api.ResolverBuilder#handler(Class, NodeHandler)}.
 */
@FunctionalInterface
public interface NodeHandler<N extends Node>
{
	Value evaluate(N node, EvaluationContext context);
}
