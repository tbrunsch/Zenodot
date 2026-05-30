package dd.kms.zenodotx.newconcept.characters;

import dd.kms.zenodotx.newconcept.ParserStateMachineResult;

public class IgnoreTokenRule implements TokenRule
{
	private final TokenRule	rule;

	public IgnoreTokenRule(TokenRule rule) {
		this.rule = rule;
	}

	@Override
	public TokenParserStateMachine createStateMachine() {
		return new IgnoreTokenParserStateMachine(rule);
	}

	private static class IgnoreTokenParserStateMachine implements TokenParserStateMachine
	{
		private final TokenParserStateMachine	stateMachine;

		IgnoreTokenParserStateMachine(TokenRule rule) {
			this.stateMachine = rule.createStateMachine();
		}

		@Override
		public ParserStateMachineResult consume(char c, TextConsumer textConsumer) {
			return stateMachine.consume(c, IgnoringTextConsumer.TEXT_CONSUMER);
		}
	}
}
