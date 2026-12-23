package dd.kms.zenodot.v2.core.tokens;

/**
 * Kind of a token. Token types are compared by identity: two token types with the same name are
 * different token types.
 */
public final class TokenType
{
	/**
	 * Returned by the tokenizer when the end of the text has been reached.
	 */
	public static final TokenType	END_OF_TEXT	= new TokenType("end of text");

	/**
	 * An empty token at the caret, which the parser returns when it parses a text for code completion and the caret is
	 * between two tokens. A parselet that finds it instead of an operand or a name creates an empty node there, as for any
	 * other unexpected token. So {@code f(|)} is parsed with one argument, which can be completed.
	 */
	public static final TokenType	CARET		= new TokenType("caret");

	/**
	 * Returned by the tokenizer when no token rule matches. Such a token covers exactly one character.
	 */
	public static final TokenType	UNKNOWN		= new TokenType("unknown character");

	private final String	name;

	public TokenType(String name) {
		this.name = name;
	}

	public String getName() {
		return name;
	}

	@Override
	public String toString() {
		return name;
	}
}
