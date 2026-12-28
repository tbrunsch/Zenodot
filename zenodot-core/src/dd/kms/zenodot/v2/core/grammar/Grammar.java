package dd.kms.zenodot.v2.core.grammar;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.tokens.TokenContext;
import dd.kms.zenodot.v2.core.tokens.TokenType;
import dd.kms.zenodot.v2.core.tokens.Tokenizer;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Immutable grammar: token rules and parselets. Create it with {@link #builder()}. A grammar can be
 * extended by creating a builder from it with {@link #toBuilder()}.
 */
public final class Grammar
{
	public static GrammarBuilder builder() {
		return new GrammarBuilder();
	}

	private final GrammarBuilder	state;
	private final TokenContext		tokenContext;

	/**
	 * Texts that are no symbols, but can be read as one token, see {@link #checkIsToken(String)}
	 */
	private final Set<String>		otherTokenTexts	= ConcurrentHashMap.newKeySet();

	Grammar(GrammarBuilder state) {
		this.state = state;
		this.tokenContext = new TokenContext(state.triviaRules, state.tokenRules);
	}

	public TokenContext getTokenContext() {
		return tokenContext;
	}

	@Nullable
	public PrefixParselet getPrefixParselet(TokenType tokenType) {
		return state.prefixParselets.get(tokenType);
	}

	@Nullable
	public InfixEntry getInfixEntry(TokenType tokenType) {
		return state.infixEntries.get(tokenType);
	}

	@Nullable
	public StatementParselet getStatementParselet(TokenType tokenType) {
		return state.statementParselets.get(tokenType);
	}

	/**
	 * Returns whether statements starting with this token belong to the header of a text (see
	 * {@link GrammarBuilder#headerStatement(String, StatementParselet)})
	 */
	public boolean isHeaderStatement(TokenType tokenType) {
		return state.headerStatementTypes.contains(tokenType);
	}

	@Nullable
	public StatementParselet getDefaultStatementParselet() {
		return state.defaultStatementParselet;
	}

	/**
	 * Returns the token type of a registered symbol or keyword
	 *
	 * @throws IllegalArgumentException if no such symbol has been registered
	 */
	public TokenType getSymbol(String text) {
		TokenType type = state.symbols.get(text);
		if (type == null) {
			throw new IllegalArgumentException("Unknown symbol '" + text + "'");
		}
		return type;
	}

	@Nullable
	public TokenType findSymbol(String text) {
		return state.symbols.get(text);
	}

	/**
	 * Returns the token type of a contextual keyword (see {@link GrammarBuilder#contextualKeyword(String)}), or
	 * {@code null} if {@code text} is none
	 */
	@Nullable
	public TokenType findContextualKeyword(String text) {
		return state.contextualKeywords.contains(text) ? state.symbols.get(text) : null;
	}

	/**
	 * Checks that the tokenizer can read {@code text} as one token, because otherwise a parselet that asks for it never finds it. A word
	 * need not be registered as symbol if it can be read as a name.
	 *
	 * @throws IllegalStateException if the language has forgotten to register the symbol {@code text}
	 */
	public void checkIsToken(String text) {
		if (state.symbols.containsKey(text) || otherTokenTexts.contains(text)) {
			return;
		}
		if (Tokenizer.readToken(text, 0, tokenContext).getEnd() != text.length()) {
			throw new IllegalStateException("The symbol '" + text + "' is not registered. The language must call GrammarBuilder.symbol() for it, or the parselet must implement SymbolProvider.");
		}
		otherTokenTexts.add(text);
	}

	/**
	 * Returns the token types of all symbols and keywords by their text
	 */
	public Map<String, TokenType> getSymbols() {
		return Collections.unmodifiableMap(state.symbols);
	}

	/**
	 * Returns a builder initialized with this grammar. Changing the builder does not change this grammar.
	 */
	public GrammarBuilder toBuilder() {
		return new GrammarBuilder(state);
	}
}
