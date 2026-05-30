package dd.kms.zenodotx.newconcept.characters;

import dd.kms.zenodotx.newconcept.ParserStateMachineResult;

import java.util.function.Predicate;

public class CharacterTokenRuleImpl implements CharacterTokenRule
{
	private final Predicate<Character>	predicate;

	public CharacterTokenRuleImpl(Predicate<Character> predicate) {
		this.predicate = predicate;
	}

	@Override
	public Predicate<Character> getPredicate() {
		return predicate;
	}

	@Override
	public TokenParserStateMachine createStateMachine() {
		return new CharacterTokenParserStateMachine();
	}

	private class CharacterTokenParserStateMachine implements TokenParserStateMachine
	{
		private boolean consumedCharacter;

		@Override
		public ParserStateMachineResult consume(char c, TextConsumer textConsumer) {
			if (consumedCharacter) {
				return ParserStateMachineResult.REACHED_END;
			}
			if (c != TokenRules.EOI && predicate.test(c)) {
				consumedCharacter = true;
				textConsumer.consume(c);
				return ParserStateMachineResult.CONSUMED;
			}
			return ParserStateMachineResult.UNEXPECTED;
		}
	}
}
