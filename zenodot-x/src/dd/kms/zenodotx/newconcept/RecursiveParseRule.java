package dd.kms.zenodotx.newconcept;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class RecursiveParseRule implements NodeCreatingRule
{
	private final RuleRegistry		registry;
	private final ParserState parserState;

	public RecursiveParseRule(RuleRegistry registry, ParserState parserState) {
		this.registry = registry;
		this.parserState = parserState;
	}

	@Override
	public ParserStateMachine toStateMachine(SemanticId ignored) {
		return new RecursiveParseRuleStateMachine(registry.getRootRules(parserState));
	}

	private class RecursiveParseRuleStateMachine implements ParserStateMachine
	{
		private Node	node;

		// TODO: A Map seems to be an overkill. A List of Pairs might do as well
		private Map<RuleData, ParserStateMachine>	stateMachinesByRules;
		private ParserStateMachineResult[] 			parseResults;

		private RecursiveParseRuleStateMachine(Collection<RuleData> rules) {
			initState(rules);
		}

		@Override
		public Node getASTNode() {
			return node;
		}

		private void initState(Collection<RuleData> rules) {
			stateMachinesByRules = rules.stream().collect(Collectors.toMap(
				rule -> rule,
				rule -> rule.toStateMachine(),
				(u, v) -> {
					throw new IllegalStateException("Found duplicate key when creating Map");
				},
				HashMap::new
			));
			parseResults = new ParserStateMachineResult[rules.size()];
		}

		@Override
		public ParserStateMachineResult consume(char c) {
			while (true) {
				List<RuleData> possibleRules = new ArrayList<>(stateMachinesByRules.keySet());
				boolean anyConsumed = false;
				boolean anyReachedEnd = false;
				for (int i = 0; i < possibleRules.size(); i++) {
					RuleData possibleRule = possibleRules.get(i);
					ParserStateMachine stateMachine = stateMachinesByRules.get(possibleRule);
					ParserStateMachineResult result = stateMachine.consume(c);
					parseResults[i] = result;
					anyConsumed |= (result == ParserStateMachineResult.CONSUMED);
					anyReachedEnd |= (result == ParserStateMachineResult.REACHED_END);
				}
				if (anyConsumed) {
					// Parsing continues -> Remove all parsers that could not consume a character
					for (int i = 0; i < possibleRules.size(); i++) {
						RuleData possibleRule = possibleRules.get(i);
						ParserStateMachineResult result = parseResults[i];
						if (result != ParserStateMachineResult.CONSUMED) {
							stateMachinesByRules.remove(possibleRule);
						}
					}
					return ParserStateMachineResult.CONSUMED;
				} else if (anyReachedEnd) {
					// Syntactic match
					List<RuleData> matchingRules = new ArrayList<>();
					for (int i = 0; i < possibleRules.size(); i++) {
						RuleData possibleRule = possibleRules.get(i);
						ParserStateMachineResult result = parseResults[i];
						if (result == ParserStateMachineResult.REACHED_END) {
							matchingRules.add(possibleRule);
						}
					}
					final RuleData matchingRule;
					boolean uniqueMatch = matchingRules.size() == 1;
					if (uniqueMatch) {
						matchingRule = matchingRules.get(0);
					} else {
						Map<RuleData, Node> nodesByRules = matchingRules.stream().collect(Collectors.toMap(
							rule -> rule,
							rule -> stateMachinesByRules.get(rule).getASTNode()
						));
						matchingRule = selectBestMatchingRule(nodesByRules, node);
					}
					ParserStateMachine stateMachine = stateMachinesByRules.get(matchingRule);
					Node nextNode = stateMachine.getASTNode();
					NodeAttachmentMode nodeAttachmentMode = matchingRule.nodeAttachmentMode;
					node = attachNode(node, nextNode, nodeAttachmentMode);
					Collection<RuleData> rules = registry.getTailRules(matchingRule.stateAfterParsing);
					initState(rules);

					// continue with next state...
				} else {
					// No match
					return ParserStateMachineResult.UNEXPECTED;

					// TODO: Continue gracefully
				}
			}
		}

		private RuleData selectBestMatchingRule(Map<RuleData, Node> nodesByMatchingRules, Node prevNode) {
			RuleData bestMatchingRule = null;
			boolean bestResolved = false;
			double bestPrecedence = Double.NEGATIVE_INFINITY;
			boolean uniqueMatch = false;
			for (RuleData matchingRule : nodesByMatchingRules.keySet()) {
				Node node = nodesByMatchingRules.get(matchingRule);
				NodeAttachmentMode nodeAttachmentMode = matchingRule.nodeAttachmentMode;
				attachNode(prevNode, node, nodeAttachmentMode);

				registry.resolve(node);
				ResolutionResult resolutionResult = node.getResolutionResult();
				boolean resolved = resolutionResult.isResolved();
				double precedence = matchingRule.precedence;

				final int comparison;
				if (resolved) {
					comparison = bestResolved	? Double.compare(bestPrecedence, precedence)
						: 1;
				} else {
					comparison = bestResolved	? -1
						: Double.compare(bestPrecedence, precedence);
				}
				if (comparison > 0) {
					bestMatchingRule = matchingRule;
					bestResolved = resolved;
					bestPrecedence = precedence;
					uniqueMatch = true;
				} else if (comparison == 0) {
					uniqueMatch = false;
				}

				// Revert attaching node because it was just for trial and error
				detachNode(node);
			}

			// TODO: Handle uniqueMatch
			return bestMatchingRule;
		}
	}

	/**
	 * Attaches nodeToAttach to the currentRoot and returns the new root of syntax tree
	 */
	private Node attachNode(Node currentRoot, Node nodeToAttach, NodeAttachmentMode mode) {
		Node parent = mode == NodeAttachmentMode.AS_PARENT ? nodeToAttach : currentRoot;
		Node child = mode == NodeAttachmentMode.AS_PARENT ? currentRoot : nodeToAttach;
		addChildToParent(child, parent);
		return parent;
	}

	/**
	 * Detaches the specified node from the AST. Throws an exception if the remaining nodes
	 * don't form a single AST.
	 */
	private void detachNode(Node node) {
		Node parent = node.getParent();
		if (parent != null) {
			removeChildFromParent(node, parent);
		} else {
			List<Node> children = node.getChildren();
			children.forEach(child -> removeChildFromParent(child, node));
		}
	}

	private void addChildToParent(Node child, Node parent)  {
		if (child == null || parent == null) {
			return;
		}
		parent.addChild(child);
		child.setParent(parent);
	}

	private void removeChildFromParent(Node child, Node parent) {
		parent.removeChild(child);
		child.clearParent();
	}
}
