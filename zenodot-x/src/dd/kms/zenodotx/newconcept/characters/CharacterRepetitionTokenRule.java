package dd.kms.zenodotx.newconcept.characters;

import com.google.common.base.Preconditions;
import dd.kms.zenodotx.newconcept.ParserStateMachineResult;

import java.util.function.Predicate;

/**
 * Optimized implementation of {@link RepetitionTokenRule} for single characters
 */
public class CharacterRepetitionTokenRule implements TokenRule
{
	private final Predicate<Character>	predicate;
	private final int					minOccurrences;
	private final int					maxOccurrences;

	public CharacterRepetitionTokenRule(CharacterTokenRule rule, int minOccurrences, int maxOccurrences) {
		Preconditions.checkArgument(minOccurrences >= 0, "minOccurrences must be non-negative, but is " + minOccurrences);
		Preconditions.checkArgument(maxOccurrences >= 0, "maxOccurrences must be non-negative, but is " + maxOccurrences);
		Preconditions.checkArgument(maxOccurrences >= minOccurrences, "maxOccurrences is lower than minOccurrences: " + maxOccurrences + " < " + minOccurrences);
		this.predicate = rule.getPredicate();
		this.minOccurrences = minOccurrences;
		this.maxOccurrences = maxOccurrences;
	}

	@Override
	public TokenParserStateMachine createStateMachine() {
		return new CharacterRepetitionTokenParserStateMachine();
	}

	private class CharacterRepetitionTokenParserStateMachine implements TokenParserStateMachine
	{
		private int numConsumedCharacters;

		@Override
		public ParserStateMachineResult consume(char c, TextConsumer textConsumer) {
			if (numConsumedCharacters == maxOccurrences) {
				return ParserStateMachineResult.REACHED_END;
			}
			if (predicate.test(c)) {
				numConsumedCharacters++;
				textConsumer.consume(c);
				return ParserStateMachineResult.CONSUMED;
			}
			return numConsumedCharacters < minOccurrences ? ParserStateMachineResult.UNEXPECTED : ParserStateMachineResult.REACHED_END;
		}
	}
}
