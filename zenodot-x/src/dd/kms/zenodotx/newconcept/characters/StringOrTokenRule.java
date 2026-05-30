package dd.kms.zenodotx.newconcept.characters;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodotx.newconcept.ParserStateMachineResult;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;

/**
 * Optimized implementation of {@link OrTokenRule} for Strings
 */
public class StringOrTokenRule implements TokenRule
{
	private final List<String>	strings;

	public StringOrTokenRule(Collection<String> strings) {
		this.strings = ImmutableList.copyOf(strings);
	}

	@Override
	public TokenParserStateMachine createStateMachine() {
		return new StringOrTokenParserStateMachine(strings);
	}

	private static class StringOrTokenParserStateMachine implements TokenParserStateMachine
	{
		private final List<String>	strings;
		private int 				numParsedCharacters;

		StringOrTokenParserStateMachine(List<String> strings) {
			this.strings = new ArrayList<>(strings);
		}

		@Override
		public ParserStateMachineResult consume(char c, TextConsumer textConsumer) {
			Iterator<String> iter = strings.iterator();
			List<String> possibleResultStrings = null;
			while (iter.hasNext()) {
				String s = iter.next();
				if (numParsedCharacters == s.length()) {
					if (possibleResultStrings == null) {
						possibleResultStrings = new ArrayList<>();
					}
					possibleResultStrings.add(s);
					iter.remove();
				} else if (s.charAt(numParsedCharacters) != c) {
					iter.remove();
				}
			}
			numParsedCharacters++;
			if (strings.isEmpty()) {
				if (possibleResultStrings == null) {
					return ParserStateMachineResult.UNEXPECTED;
				}
				String resultString = possibleResultStrings.get(0);
				textConsumer.consume(resultString);
				return ParserStateMachineResult.REACHED_END;
			}
			return ParserStateMachineResult.CONSUMED;
		}
	}
}
