package dd.kms.zenodot.v2.customhierarchy.impl;

import dd.kms.zenodot.v2.customhierarchy.CodeCompletionObjectTreeNode;
import dd.kms.zenodot.v2.customhierarchy.HierarchyNameNode;
import dd.kms.zenodot.v2.customhierarchy.HierarchyNode;
import dd.kms.zenodot.v2.customhierarchy.ObjectTreeNode;
import dd.kms.zenodot.v2.java.api.ResolverBuilder;
import dd.kms.zenodot.v2.java.api.completion.CompletionRatings;
import dd.kms.zenodot.v2.java.api.completion.CompletionRequest;
import dd.kms.zenodot.v2.java.api.eval.EvaluationContext;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.api.matching.MatchRating;
import dd.kms.zenodot.v2.java.api.matching.TypeMatch;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.types.JavaTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class CustomHierarchyHandlers
{
	public static void register(ResolverBuilder resolver, ObjectTreeNode root) {
		resolver.handler(HierarchyNode.class, (node, ctx) -> evaluate(node, ctx, root));
		resolver.completionProvider(HierarchyNameNode.class, CustomHierarchyHandlers::complete);
	}

	/**
	 * Descends the hierarchy name by name. The parent node is passed to the completion provider as qualifier.
	 */
	private static Value evaluate(HierarchyNode node, EvaluationContext ctx, ObjectTreeNode root) {
		ObjectTreeNode current = root;
		for (HierarchyNameNode nameNode : node.getPath()) {
			ctx.completeIfTarget(nameNode, Value.of(current, JavaTypes.of(ObjectTreeNode.class)), ctx.getExpectation());
			current = findChild(current, nameNode.getName());
			if (current == null) {
				throw ctx.error(nameNode, "Unknown hierarchy node '" + nameNode.getName() + "'");
			}
		}
		Object userObject = current.getUserObject();
		// like a constant: the declared type is the runtime type of the user object
		return ctx.createValue(userObject, userObject == null ? JavaTypes.OBJECT : JavaTypes.withUnknownArguments(userObject.getClass()));
	}

	private static ObjectTreeNode findChild(ObjectTreeNode parent, String name) {
		for (ObjectTreeNode child : parent.getChildNodes()) {
			if (Objects.equals(child.getName(), name)) {
				return child;
			}
		}
		return null;
	}

	private static List<CodeCompletion> complete(HierarchyNameNode node, CompletionRequest request) {
		ObjectTreeNode parent = (ObjectTreeNode) request.getQualifier().getObject();
		String typedText = request.getTextToComplete();
		int insertionBegin = request.getInsertionBegin();
		int insertionEnd = request.getInsertionEnd();
		List<CodeCompletion> completions = new ArrayList<>();
		for (ObjectTreeNode child : parent.getChildNodes()) {
			Object userObject = child.getUserObject();
			TypeMatch typeMatch = userObject == null ? TypeMatch.NONE : request.getExpectation().rateTypeMatch(userObject.getClass());
			MatchRating rating = CompletionRatings.rate(typedText, child.getName(), typeMatch);
			completions.add(new CodeCompletionObjectTreeNode(child, insertionBegin, insertionEnd, rating));
		}
		return completions;
	}
}
