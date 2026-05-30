package dd.kms.zenodotx.newconcept.characters;

import dd.kms.zenodotx.newconcept.NodeCreatingRule;
import dd.kms.zenodotx.newconcept.ParserStateMachine;
import dd.kms.zenodotx.newconcept.SemanticId;

public interface TokenRule extends NodeCreatingRule
{
	TokenParserStateMachine createStateMachine();

	default TokenRule then(TokenRule next) {
		return new ThenTokenRule(this, next);
	}

	@Override
	default ParserStateMachine toStateMachine(SemanticId semanticId) {
		TokenParserStateMachine stateMachine = createStateMachine();
		return new ParserStateMachineForTokenRule(stateMachine, semanticId);
	}
}
