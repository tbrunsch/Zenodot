package dd.kms.zenodot.v2.java.api.completion;

import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;

import java.util.List;

/**
 * Provides completions for nodes of one kind. Several providers can be registered for the same node class;
 * their completions are merged. A provider is asked when a handler calls
 * {@link dd.kms.zenodot.v2.java.api.eval.EvaluationContext#completeIfTarget} for a node of that class.
 */
@FunctionalInterface
public interface CompletionProvider<N extends Node>
{
	List<? extends CodeCompletion> getCompletions(N node, CompletionRequest request);
}
