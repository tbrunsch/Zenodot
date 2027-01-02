package dd.kms.zenodot.tests.scripts;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * A script of the collection with one random change. Most changes concern a token, because an agent rather forgets a bracket than half of a
 * name. Changes of single characters lead to what no change of a token can produce, e.g. strings and comments without an end.
 */
final class ScriptChange
{
	enum Kind
	{
		DELETE_TOKEN, DUPLICATE_TOKEN, SWAP_TOKENS, REPLACE_TOKEN, REPLACE_BY_SIMILAR_TOKEN, INSERT_TOKEN, CUT_OFF_BEFORE_TOKEN,
		DELETE_CHARACTER, REPLACE_CHARACTER, INSERT_CHARACTER, CUT_OFF_BEFORE_CHARACTER;

		boolean isCutOff() {
			return this == CUT_OFF_BEFORE_TOKEN || this == CUT_OFF_BEFORE_CHARACTER;
		}
	}

	private static final Pattern	TOKEN		= Pattern.compile("\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|\\d[\\w.]*|\\w+|>>>=|<<=|>>=|->|::|\\+\\+|--|&&|\\|\\||[-+*/%&|^=!<>]=|\\S");
	private static final Pattern	TRIVIA		= Pattern.compile("(?:\\s|//[^\\n]*|/\\*(?s:.*?)\\*/)*");

	// what has a meaning in Java, and what rarely occurs: control characters, other digits and blanks, half of a surrogate pair
	private static final String		CHARACTERS	= "\"'\\/*{}()[]<>;.,:?!&|=+-@#$_019xeLfu \n\t\r\0\u001a\u00a0\u00e9\u0660\u2028\ufeff\ud83d\ude00";

	private final String	script;
	private final int		number;
	private final Kind		kind;
	private final int		position;
	private final String	text;
	private final String	description;

	private ScriptChange(String script, int number, Kind kind, int position, String text, String description) {
		this.script = script;
		this.number = number;
		this.kind = kind;
		this.position = position;
		this.text = text;
		this.description = description;
	}

	/**
	 * @param number	the changes with the numbers 0, 1, 2 … are of different kinds. The same number and seed always lead to the same change.
	 */
	static ScriptChange create(String script, String text, int number, long seed) {
		SplittableRandom random = new SplittableRandom((script + "/" + number + "/" + seed).hashCode());
		Kind kind = Kind.values()[number % Kind.values().length];
		return kind.ordinal() <= Kind.CUT_OFF_BEFORE_TOKEN.ordinal()
			? changeToken(script, text, number, kind, random)
			: changeCharacter(script, text, number, kind, random);
	}

	private static ScriptChange changeToken(String script, String text, int number, Kind kind, SplittableRandom random) {
		List<int[]> tokens = getTokens(text);
		// the last token has no successor to be swapped with
		int index = random.nextInt(tokens.size() - 1);
		int start = tokens.get(index)[0];
		int end = tokens.get(index)[1];
		String token = text.substring(start, end);
		String before = text.substring(0, start);
		String after = text.substring(end);
		// blanks prevent that two tokens become one
		switch (kind) {
			case DELETE_TOKEN:
				return new ScriptChange(script, number, kind, start, before + " " + after, token);
			case DUPLICATE_TOKEN:
				return new ScriptChange(script, number, kind, start, before + token + " " + token + after, token);
			case SWAP_TOKENS: {
				int nextStart = tokens.get(index + 1)[0];
				int nextEnd = tokens.get(index + 1)[1];
				String next = text.substring(nextStart, nextEnd);
				String changed = before + next + " " + text.substring(end, nextStart) + token + " " + text.substring(nextEnd);
				return new ScriptChange(script, number, kind, start, changed, token + " and " + next);
			}
			case CUT_OFF_BEFORE_TOKEN:
				return new ScriptChange(script, number, kind, start, before, token);
			default:
				break;
		}
		List<String> others = tokens.stream()
			.map(range -> text.substring(range[0], range[1]))
			.filter(other -> kind != Kind.REPLACE_BY_SIMILAR_TOKEN || isSimilar(other, token))
			.filter(other -> kind == Kind.INSERT_TOKEN || !other.equals(token))
			.collect(Collectors.toList());
		// a script without a similar token, e.g. with a single character literal
		String other = others.isEmpty() ? token + " " + token : others.get(random.nextInt(others.size()));
		return kind == Kind.INSERT_TOKEN
			? new ScriptChange(script, number, kind, start, before + " " + other + " " + token + after, other + " before " + token)
			: new ScriptChange(script, number, kind, start, before + " " + other + " " + after, token + " by " + other);
	}

	private static ScriptChange changeCharacter(String script, String text, int number, Kind kind, SplittableRandom random) {
		int position = random.nextInt(text.length());
		String before = text.substring(0, position);
		String character = text.substring(position, position + 1);
		String after = text.substring(position + 1);
		char other = CHARACTERS.charAt(random.nextInt(CHARACTERS.length()));
		switch (kind) {
			case DELETE_CHARACTER:
				return new ScriptChange(script, number, kind, position, before + after, character);
			case REPLACE_CHARACTER:
				return new ScriptChange(script, number, kind, position, before + other + after, character + " by " + other);
			case INSERT_CHARACTER:
				return new ScriptChange(script, number, kind, position, before + other + character + after, other + " before " + character);
			case CUT_OFF_BEFORE_CHARACTER:
				return new ScriptChange(script, number, kind, position, before, character);
			default:
				throw new IllegalArgumentException("No change of a character: " + kind);
		}
	}

	/**
	 * @return start and end of each token, without comments
	 */
	private static List<int[]> getTokens(String text) {
		List<int[]> tokens = new ArrayList<>();
		Matcher trivia = TRIVIA.matcher(text);
		Matcher token = TOKEN.matcher(text);
		int pos = 0;
		while (true) {
			trivia.region(pos, text.length()).lookingAt();
			if (!token.region(trivia.end(), text.length()).lookingAt()) {
				return tokens;
			}
			tokens.add(new int[]{ token.start(), token.end() });
			pos = token.end();
		}
	}

	/**
	 * Such a token often leads to a script without syntax errors, whose types or values are wrong
	 */
	private static boolean isSimilar(String token1, String token2) {
		return getCategory(token1) == getCategory(token2);
	}

	private static int getCategory(String token) {
		char c = token.charAt(0);
		List<String> categories = Arrays.asList("\"", "'", "(){}[];,.");
		int category = IntStream.range(0, categories.size()).filter(i -> categories.get(i).indexOf(c) >= 0).findFirst().orElse(-1);
		return category >= 0 ? category
			: Character.isDigit(c) ? 3
			: Character.isUpperCase(c) ? 4		// usually a class
			: Character.isLetter(c) ? 5			// a keyword, variable or method
			: 6;								// an operator
	}

	String getScript() {
		return script;
	}

	Kind getKind() {
		return kind;
	}

	/**
	 * @return where the text starts to differ from the script
	 */
	int getPosition() {
		return position;
	}

	String getText() {
		return text;
	}

	@Override
	public String toString() {
		String printable = description.chars()
			.mapToObj(c -> c >= ' ' && c < 127 ? String.valueOf((char) c) : String.format("\\u%04x", c))
			.collect(Collectors.joining());
		return script + ", number " + number + ": " + kind + " at position " + position + ": " + printable;
	}
}
