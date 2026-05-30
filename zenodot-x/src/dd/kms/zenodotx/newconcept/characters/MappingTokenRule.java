package dd.kms.zenodotx.newconcept.characters;

import dd.kms.zenodotx.newconcept.ParserStateMachineResult;

import java.util.function.Function;

public class MappingTokenRule implements TokenRule
{
	private final TokenRule					rule;
	private final Function<String, String>	mapping;

	public MappingTokenRule(TokenRule rule, Function<String, String> mapping) {
		this.rule = rule;
		this.mapping = mapping;
	}

	@Override
	public TokenParserStateMachine createStateMachine() {
		return new MappingCharacterTokenStateMachine(rule);
	}

	private class MappingCharacterTokenStateMachine implements TokenParserStateMachine
	{
		private final TokenParserStateMachine	stateMachine;
		private final TextConsumer				textConsumer	= new DefaultTextConsumer();

		private MappingCharacterTokenStateMachine(TokenRule rule) {
			this.stateMachine = rule.createStateMachine();
		}

		@Override
		public ParserStateMachineResult consume(char c, TextConsumer textConsumer) {
			ParserStateMachineResult result = stateMachine.consume(c, this.textConsumer);
			if (result == ParserStateMachineResult.REACHED_END) {
				String string = this.textConsumer.getText();
				String mappedString = mapping.apply(string);
				textConsumer.consume(mappedString);
			}
			return result;
		}
	}
}
