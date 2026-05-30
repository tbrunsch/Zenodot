package dd.kms.zenodotx.newconcept;

class RuleData
{
	final Rule rule;
	final SemanticId semanticId;
	final ParserState stateAfterParsing;
	final double precedence;
	final NodeAttachmentMode nodeAttachmentMode;

	RuleData(Rule rule, SemanticId semanticId, ParserState stateAfterParsing, NodeAttachmentMode nodeAttachmentMode, double precedence) {
		this.rule = rule;
		this.stateAfterParsing = stateAfterParsing;
		this.semanticId = semanticId;
		this.precedence = precedence;
		this.nodeAttachmentMode = nodeAttachmentMode;
	}

	public ParserStateMachine toStateMachine() {
		return rule.toStateMachine(semanticId);
	}
}
