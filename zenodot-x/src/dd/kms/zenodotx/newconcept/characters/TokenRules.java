package dd.kms.zenodotx.newconcept.characters;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import dd.kms.zenodotx.newconcept.ParserStateMachineResult;

import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

public class TokenRules
{
	public static final char		EOI	= 0;

	public static final TokenRule	EMPTY	= string("");

	public static CharacterTokenRule character(char character) {
		return new CharacterTokenRuleImpl(c -> c == character);
	}

	public static CharacterTokenRule anyCharacterOf(char... characters) {
		ImmutableSet.Builder<Character> builder = ImmutableSet.builder();
		for (char character : characters) {
			builder.add(character);
		}
		return anyCharacterOf(builder.build());
	}

	public static CharacterTokenRule anyCharacterOf(Collection<Character> characters) {
		Set<Character> characterSet = ImmutableSet.copyOf(characters);
		return anyCharacterMatching(characterSet::contains);
	}

	public static CharacterTokenRule anyCharacterMatching(Predicate<Character> predicate) {
		return new CharacterTokenRuleImpl(predicate);
	}

	public static TokenRule string(String s) {
		return anyStringOf(s);
	}

	public static TokenRule anyStringOf(String... strings) {
		return anyStringOf(ImmutableSet.copyOf(strings));
	}

	public static TokenRule anyStringOf(Collection<String> strings) {
		return new StringOrTokenRule(strings);
	}

	public static TokenRule or(TokenRule... rules) {
		return or(ImmutableList.copyOf(rules));
	}

	public static TokenRule or(Collection<TokenRule> rules) {
		return new OrTokenRule(rules);
	}

	public static CharacterTokenRule not(char character) {
		return not(character(character));
	}

	public static CharacterTokenRule not(CharacterTokenRule rule) {
		return new CharacterTokenRuleImpl(rule.getPredicate().negate());
	}

	public static CharacterTokenRule noCharacterOf(char... characters) {
		return not(anyCharacterOf(characters));
	}

	public static CharacterTokenRule noCharacterOf(Collection<Character> characters) {
		return not(anyCharacterOf(characters));
	}

	public static TokenRule repeat(CharacterTokenRule rule) {
		return repeat(rule, 0, Integer.MAX_VALUE);
	}

	public static TokenRule repeat(CharacterTokenRule rule, int minOccurrences, int maxOccurrences) {
		return new CharacterRepetitionTokenRule(rule, minOccurrences, maxOccurrences);
	}

	public static TokenRule repeat(TokenRule rule) {
		return repeat(rule, 0, Integer.MAX_VALUE);
	}

	public static TokenRule repeat(TokenRule rule, int minOccurrences, int maxOccurrences) {
		return new RepetitionTokenRule(rule, minOccurrences, maxOccurrences);
	}

	public static TokenRule ignore(char character) {
		return ignore(character(character));
	}

	public static TokenRule ignore(TokenRule rule) {
		return new IgnoreTokenRule(rule);
	}

	public static TokenRule mapCharacter(CharacterTokenRule rule, Function<Character, String> mapping) {
		Function<String, String> stringMapping = s -> {
			if (s.length() != 1) {
				throw new IllegalStateException("Expected single character from CharacterTokenRule, but got " + s.length());
			}
			char c = s.charAt(0);
			return mapping.apply(c);
		};

		return mapString(rule, stringMapping);
	}

	public static TokenRule mapString(TokenRule rule, Function<String, String> mapping) {
		return new MappingTokenRule(rule, mapping);
	}

	public static void main(String[] args) {
		Map<Character, String> escapedCharacters = ImmutableMap.<Character, String>builder()
			.put('t', "\t")
			.put('b', "\b")
			.put('n', "\n")
			.put('r', "\r")
			.put('f', "\f")
			.put('\'', "'")
			.put('"', "\"")
			.put('\\', "\\")
			.build();

		TokenRule stringLiteralRule = ignore(character('"'))
			.then(
				repeat(
					or(
						ignore(character('\\')).then(mapCharacter(anyCharacterOf('t', 'b', 'n', 'r', 'f', '\'', '\"', '\\'), escapedCharacters::get)),
						noCharacterOf('"', '\\')
					)
				)
			).then(ignore(character('"')));

		testRule(stringLiteralRule, "A", null);
		testRule(stringLiteralRule, "\"\\m", null);
		testRule(stringLiteralRule, "\"\\\"", null);
		testRule(stringLiteralRule, "", null);
		testRule(stringLiteralRule, "\"", null);
		testRule(stringLiteralRule, "\"A", null);

		testRule(stringLiteralRule, "\"\"", "");
		testRule(stringLiteralRule, "\"\".", "");
		testRule(stringLiteralRule, "\"\\n\".", "\n");
		testRule(stringLiteralRule, "\"Hello\\nWorld\".", "Hello\nWorld");

	}

	private static void testRule(TokenRule rule, String input, String expectation) {
		TokenParserStateMachine stateMachine = rule.createStateMachine();
		TextConsumer textConsumer = new DefaultTextConsumer();
		for (int i = 0; i <= input.length(); i++) {
			char c = i < input.length() ? input.charAt(i) : EOI;
			ParserStateMachineResult result = stateMachine.consume(c, textConsumer);
			switch (result) {
				case CONSUMED:
					break;
				case REACHED_END:
					if (!Objects.equals(textConsumer.getText(), expectation)) {
						throw new IllegalStateException("Unexpected result for input \"" + input + "\": Expected: \"" + expectation + "\", actual: \"" + textConsumer.getText() + "\"");
					}
					return;
				case UNEXPECTED:
					if (expectation != null) {
						throw new IllegalStateException("Unexpected result for input \"" + input + "\": Expected: \"" + expectation + "\", actual: error");
					}
					return;
				default:
					throw new IllegalStateException("Unexpected value: " + result);
			}
		}
		if (!Objects.equals(textConsumer.getText(), expectation)) {
			throw new IllegalStateException("Unexpected result for input \"" + input + "\": Expected: \"" + expectation + "\", actual: \"" + textConsumer.getText() + "\"");
		}
	}
}
