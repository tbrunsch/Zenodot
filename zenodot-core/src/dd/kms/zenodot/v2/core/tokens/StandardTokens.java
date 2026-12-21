package dd.kms.zenodot.v2.core.tokens;

/**
 * Token types and rules that many simple DSLs need
 */
public final class StandardTokens
{
	public static final TokenType	IDENTIFIER		= new TokenType("identifier");
	public static final TokenType	DECIMAL_NUMBER	= new TokenType("number");
	public static final TokenType	STRING			= new TokenType("string literal");

	/**
	 * Java identifiers
	 */
	public static TokenRule identifiers() {
		return TokenRules.identifier(IDENTIFIER);
	}

	/**
	 * Decimal numbers with optional fraction, e.g. {@code 42} or {@code 3.14}
	 */
	public static TokenRule decimalNumbers() {
		return TokenRules.pattern(DECIMAL_NUMBER, "[0-9]+(\\.[0-9]+)?");
	}

	/**
	 * String literals in double quotes with backslash as escape character
	 */
	public static TokenRule doubleQuotedStrings() {
		return TokenRules.quoted(STRING, '"', '\\');
	}

	/**
	 * String literals in single quotes with backslash as escape character
	 */
	public static TokenRule singleQuotedStrings() {
		return TokenRules.quoted(STRING, '\'', '\\');
	}

	/**
	 * Whitespace as only trivia
	 */
	public static TokenRule whitespace() {
		return TokenRules.whitespace();
	}
}
