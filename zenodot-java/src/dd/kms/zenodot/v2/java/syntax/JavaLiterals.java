package dd.kms.zenodot.v2.java.syntax;

import dd.kms.zenodot.v2.core.common.Nullable;

/**
 * Converts the text of Java literals into values
 */
public final class JavaLiterals
{
	/**
	 * Converts a number literal into an {@link Integer}, {@link Long}, {@link Float} or {@link Double}
	 *
	 * @throws IllegalArgumentException if the literal is invalid or out of range
	 */
	public static Object parseNumber(String literal) {
		String text = literal.replace("_", "");
		char last = Character.toLowerCase(text.charAt(text.length() - 1));
		boolean isHex = text.startsWith("0x") || text.startsWith("0X");
		boolean isBinary = text.startsWith("0b") || text.startsWith("0B");
		if (isHex && (text.contains("p") || text.contains("P"))) {
			// e.g. 0x1.8p1; the exponent tells it apart from an integer such as 0x1F
			return last == 'f' ? checkFinite(Float.parseFloat(text), literal) : checkFinite(Double.parseDouble(text), literal);
		}
		if (!isHex && !isBinary) {
			if (last == 'f') {
				return checkFinite(Float.parseFloat(text), literal);
			}
			if (last == 'd' || text.contains(".") || text.contains("e") || text.contains("E")) {
				return checkFinite(Double.parseDouble(text), literal);
			}
		}
		boolean isLong = last == 'l';
		String digits = isLong ? text.substring(0, text.length() - 1) : text;
		int radix = 10;
		if (isHex) {
			radix = 16;
			digits = digits.substring(2);
		} else if (isBinary) {
			radix = 2;
			digits = digits.substring(2);
		} else if (digits.length() > 1 && digits.startsWith("0")) {
			radix = 8;
			digits = digits.substring(1);
		}
		if (digits.isEmpty()) {
			throw new IllegalArgumentException("Invalid number literal '" + literal + "'");
		}
		if (radix == 10) {
			try {
				return isLong ? (Object) Long.parseLong(digits) : (Object) Integer.parseInt(digits);
			} catch (NumberFormatException e) {
				throw new IllegalArgumentException("Number literal '" + literal + "' is out of range");
			}
		}
		// hexadecimal, octal and binary literals may use all bits (e.g. 0xFFFFFFFF == -1)
		try {
			return isLong ? (Object) Long.parseUnsignedLong(digits, radix) : (Object) Integer.parseUnsignedInt(digits, radix);
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException("Number literal '" + literal + "' is out of range or contains invalid digits");
		}
	}

	/**
	 * Returns the smallest {@code int} or {@code long} if {@code literal} is its absolute value, i.e. {@code 2147483648} or
	 * {@code 9223372036854775808L}, otherwise {@code null}. The absolute value itself is out of range.
	 */
	@Nullable
	static Object parseNegatedSmallestNumber(String literal) {
		switch (literal.replace("_", "")) {
			case "2147483648":				return Integer.MIN_VALUE;
			case "9223372036854775808l":
			case "9223372036854775808L":	return Long.MIN_VALUE;
			default:						return null;
		}
	}

	private static Object checkFinite(float value, String literal) {
		if (Float.isInfinite(value)) {
			throw new IllegalArgumentException("Number literal '" + literal + "' is out of range");
		}
		return value;
	}

	private static Object checkFinite(double value, String literal) {
		if (Double.isInfinite(value)) {
			throw new IllegalArgumentException("Number literal '" + literal + "' is out of range");
		}
		return value;
	}

	/**
	 * Converts a character literal including the single quotes
	 */
	public static char parseCharacter(String literal) {
		if (literal.length() < 2 || !literal.endsWith("'")) {
			throw new IllegalArgumentException("Missing \"'\"");
		}
		String unescaped = unescape(literal.substring(1, literal.length() - 1));
		if (unescaped.length() != 1) {
			throw new IllegalArgumentException("A character literal must contain exactly one character");
		}
		return unescaped.charAt(0);
	}

	/**
	 * Converts a string literal including the double quotes. An unterminated literal is converted up to
	 * its end. Equal string literals yield the same object (JLS 3.10.5)
	 */
	public static String parseString(String literal) {
		boolean terminated = literal.length() >= 2 && literal.endsWith("\"");
		String content = literal.substring(1, terminated ? literal.length() - 1 : literal.length());
		return unescape(content).intern();
	}

	/**
	 * Converts a text block including its delimiters (JLS 3.10.6): line ends become {@code \n}, the common indentation and
	 * trailing whitespace are removed, and finally the escape sequences are replaced. The line of the closing delimiter counts
	 * for the indentation, blank lines don't. Like a string literal, the result is always the same object for equal texts.
	 */
	public static String parseTextBlock(String literal) {
		String delimiter = JavaTokens.TEXT_BLOCK_DELIMITER;
		String text = literal.replace("\r\n", "\n").replace('\r', '\n');
		int contentStart = text.indexOf('\n') + 1;
		if (contentStart == 0 || contentStart > text.length() - delimiter.length() || !text.endsWith(delimiter)) {
			// the tokenizer has reported what is missing
			throw new IllegalArgumentException("Incomplete text block");
		}
		String[] lines = text.substring(contentStart, text.length() - delimiter.length()).split("\n", -1);
		int indentation = Integer.MAX_VALUE;
		for (int i = 0; i < lines.length; i++) {
			int lineIndentation = getIndentation(lines[i]);
			boolean isBlank = lineIndentation == lines[i].length();
			if (!isBlank || i == lines.length - 1) {
				indentation = Math.min(indentation, lineIndentation);
			}
		}
		for (int i = 0; i < lines.length; i++) {
			String line = lines[i];
			int end = line.length();
			while (end > 0 && Character.isWhitespace(line.charAt(end - 1))) {
				end--;
			}
			lines[i] = end == 0 ? "" : line.substring(indentation, end);
		}
		return unescape(String.join("\n", lines)).intern();
	}

	private static int getIndentation(String line) {
		int indentation = 0;
		while (indentation < line.length() && Character.isWhitespace(line.charAt(indentation))) {
			indentation++;
		}
		return indentation;
	}

	/**
	 * Replaces the escape sequences of string literals and text blocks
	 */
	public static String unescape(String text) {
		StringBuilder builder = new StringBuilder(text.length());
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c != '\\') {
				builder.append(c);
				continue;
			}
			if (i + 1 >= text.length()) {
				throw new IllegalArgumentException("Incomplete escape sequence");
			}
			char next = text.charAt(++i);
			switch (next) {
				case 't':	builder.append('\t'); break;
				case 's':	builder.append(' '); break;
				case 'b':	builder.append('\b'); break;
				case 'n':	builder.append('\n'); break;
				case 'r':	builder.append('\r'); break;
				case 'f':	builder.append('\f'); break;
				case '\'':	builder.append('\''); break;
				case '"':	builder.append('"'); break;
				case '\\':	builder.append('\\'); break;
				case '\n':	break;	// only in text blocks: the text continues in the same line
				case 'u': {
					int pos = i;
					while (pos < text.length() && text.charAt(pos) == 'u') {
						pos++;
					}
					if (pos + 4 > text.length()) {
						throw new IllegalArgumentException("Invalid unicode escape sequence");
					}
					builder.append((char) Integer.parseInt(text.substring(pos, pos + 4), 16));
					i = pos + 3;
					break;
				}
				default:
					if ('0' <= next && next <= '7') {
						int maxDigits = next <= '3' ? 3 : 2;
						int end = i;
						while (end < text.length() && end - i < maxDigits && '0' <= text.charAt(end) && text.charAt(end) <= '7') {
							end++;
						}
						builder.append((char) Integer.parseInt(text.substring(i, end), 8));
						i = end - 1;
						break;
					}
					throw new IllegalArgumentException("Invalid escape sequence '\\" + next + "'");
			}
		}
		return builder.toString();
	}
}
