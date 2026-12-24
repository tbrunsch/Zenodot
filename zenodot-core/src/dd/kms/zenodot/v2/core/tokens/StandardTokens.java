package dd.kms.zenodot.v2.core.tokens;

/**
 * Token types that many simple DSLs need, with their rules. {@link TokenRules} has the building blocks for other tokens and
 * for whitespace and comments.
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
	 * Decimal numbers with optional fraction and exponent, e.g. {@code 42}, {@code 3.14}, {@code .5} or {@code 1.5E-3}.
	 * {@link Double#parseDouble(String)} can convert all of them.
	 */
	public static TokenRule decimalNumbers() {
		return TokenRules.pattern(DECIMAL_NUMBER, "([0-9]+(\\.[0-9]*)?|\\.[0-9]+)([eE][+-]?[0-9]+)?");
	}

	/**
	 * String literals in double quotes with backslash as escape character
	 */
	public static TokenRule doubleQuotedStrings() {
		return TokenRules.quoted(STRING, '"', '\\');
	}
}
