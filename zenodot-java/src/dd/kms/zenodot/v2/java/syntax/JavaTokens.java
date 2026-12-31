package dd.kms.zenodot.v2.java.syntax;

import dd.kms.zenodot.v2.core.tokens.TokenRule;
import dd.kms.zenodot.v2.core.tokens.TokenRules;
import dd.kms.zenodot.v2.core.tokens.TokenType;

/**
 * Token types and rules of Java 8 that are not fixed symbols or keywords
 */
public final class JavaTokens
{
	public static final TokenType	IDENTIFIER			= new TokenType("identifier");
	public static final TokenType	NUMBER_LITERAL		= new TokenType("number literal");
	public static final TokenType	CHARACTER_LITERAL	= new TokenType("character literal");
	public static final TokenType	STRING_LITERAL		= new TokenType("string literal");

	private static final String		EXPONENT			= "([eE][+-]?[0-9][0-9_]*)";
	private static final String		NUMBER_REGEX		=
		"0[xX]([0-9a-fA-F_]+\\.?|[0-9a-fA-F_]*\\.[0-9a-fA-F_]+)[pP][+-]?[0-9][0-9_]*[fFdD]?"
		+ "|0[xX][0-9a-fA-F_]+[lL]?"
		+ "|0[bB][01_]+[lL]?"
		+ "|[0-9][0-9_]*\\.([0-9][0-9_]*)?" + EXPONENT + "?[fFdD]?"
		+ "|\\.[0-9][0-9_]*" + EXPONENT + "?[fFdD]?"
		+ "|[0-9][0-9_]*" + EXPONENT + "[fFdD]?"
		+ "|[0-9][0-9_]*[fFdDlL]?";

	public static TokenRule identifiers() {
		return TokenRules.identifier(IDENTIFIER);
	}

	public static TokenRule numberLiterals() {
		return TokenRules.pattern(NUMBER_LITERAL, NUMBER_REGEX);
	}

	public static TokenRule characterLiterals() {
		return TokenRules.quoted(CHARACTER_LITERAL, '\'', '\\');
	}

	public static TokenRule stringLiterals() {
		return TokenRules.quoted(STRING_LITERAL, '"', '\\');
	}
}
