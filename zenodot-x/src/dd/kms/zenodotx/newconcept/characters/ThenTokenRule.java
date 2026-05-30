package dd.kms.zenodotx.newconcept.characters;

import dd.kms.zenodotx.newconcept.ParserStateMachineResult;

public class ThenTokenRule implements TokenRule
{
	private final TokenRule first;
	private final TokenRule next;

	public ThenTokenRule(TokenRule first, TokenRule next) {
		this.first = first;
		this.next = next;
	}

	@Override
	public TokenParserStateMachine createStateMachine() {
		return new ThenTokenParserStateMachine();
	}

	private class ThenTokenParserStateMachine implements TokenParserStateMachine
	{
		private TokenParserStateMachine stateMachine	= first.createStateMachine();
		private boolean					parsingNextRule;

		@Override
		public ParserStateMachineResult consume(char c, TextConsumer textConsumer) {
			ParserStateMachineResult result = stateMachine.consume(c, textConsumer);
			switch (result) {
				case CONSUMED:
				case UNEXPECTED:
					return result;
				case REACHED_END: {
					if (parsingNextRule) {
						return result;
					}
					parsingNextRule = true;
					stateMachine = next.createStateMachine();
					return stateMachine.consume(c, textConsumer);
				}
				default:
					throw new IllegalStateException("Unexpected value: " + result);
			}
		}
	}
}
