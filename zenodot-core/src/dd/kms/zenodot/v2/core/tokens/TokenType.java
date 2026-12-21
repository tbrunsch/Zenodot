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
