package dd.kms.zenodotx.newconcept;

class ThenRuleParserStateMachine implements ParserStateMachine
{
	private final Rule  		next;
	private final SemanticId	semanticId;

	private ParserStateMachine	stateMachine;
	private Node				node;
	private boolean				parsingNext;

	ThenRuleParserStateMachine(Rule first, Rule next, SemanticId semanticId) {
		this.stateMachine = first.toStateMachine(semanticId);
		this.next = next;
		this.semanticId = semanticId;
	}

	@Override
	public ParserStateMachineResult consume(char c) {
		ParserStateMachineResult result = stateMachine.consume(c);
		switch (result) {
			case CONSUMED:
			case UNEXPECTED:
				return result;
			case REACHED_END: {
				if (parsingNext) {
					return result;
				}
				node = stateMachine.getASTNode();
				parsingNext = true;
				stateMachine = next.toStateMachine(semanticId);
				return stateMachine.consume(c);
			}
			default:
				throw new IllegalStateException("Unexpected value: " + result);
		}
	}

	@Override
	public Node getASTNode() {
		return node != null ? node : stateMachine.getASTNode();
	}
}
