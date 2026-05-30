package dd.kms.zenodotx.newconcept.characters;

import com.google.common.base.Preconditions;
import dd.kms.zenodotx.newconcept.ParserStateMachineResult;

public class RepetitionTokenRule implements TokenRule
{
	private final TokenRule	rule;
	private final int		minOccurrences;
	private final int		maxOccurrences;

	public RepetitionTokenRule(TokenRule rule, int minOccurrences, int maxOccurrences) {
		Preconditions.checkArgument(minOccurrences >= 0, "minOccurrences must be non-negative, but is " + minOccurrences);
		Preconditions.checkArgument(maxOccurrences >= 0, "maxOccurrences must be non-negative, but is " + maxOccurrences);
		Preconditions.checkArgument(maxOccurrences >= minOccurrences, "maxOccurrences is lower than minOccurrences: " + maxOccurrences + " < " + minOccurrences);
		this.rule = rule;
		this.minOccurrences = minOccurrences;
		this.maxOccurrences = maxOccurrences;
	}

	@Override
	public TokenParserStateMachine createStateMachine() {
		return new RepetitionTokenParserStateMachine();
	}

	private class RepetitionTokenParserStateMachine implements TokenParserStateMachine
	{
		private TokenParserStateMachine stateMachine		= rule.createStateMachine();
		private boolean					startOfRepetition	= true;
		private int						numFullRepetitions;

		@Override
		public ParserStateMachineResult consume(char c,  TextConsumer textConsumer) {
			while (true) {
				if (numFullRepetitions == maxOccurrences) {
					return ParserStateMachineResult.REACHED_END;
				}
				ParserStateMachineResult result = stateMachine.consume(c, textConsumer);
				switch (result) {
					case CONSUMED:
						startOfRepetition = false;
						return result;
					case UNEXPECTED:
						return startOfRepetition && numFullRepetitions >= minOccurrences
							? ParserStateMachineResult.REACHED_END
							: ParserStateMachineResult.UNEXPECTED;
					case REACHED_END: {
						if (startOfRepetition && maxOccurrences == Integer.MAX_VALUE) {
							throw new IllegalStateException("Detected infinite loop");
						}
						numFullRepetitions++;
						startOfRepetition = true;
						stateMachine = rule.createStateMachine();
						break;
					}
					default:
						throw new IllegalStateException("Unexpected value: " + result);
				}
			}
		}
	}
}
