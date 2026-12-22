package dd.kms.zenodot.v2.core.grammar;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.tokens.TokenRule;
import dd.kms.zenodot.v2.core.tokens.TokenRules;
import dd.kms.zenodot.v2.core.tokens.TokenType;

import java.util.*;
import java.util.function.IntPredicate;

/**
 * Builder for {@link Grammar}. Registering a parselet for a token that already has one replaces it. An
 * extension that wants to keep the old behavior for some cases can get the old parselet first (e.g.
 * {@link #getPrefixParselet(TokenType)}) and delegate to it.
 */
public final class GrammarBuilder
{
	final List<TokenRule>						triviaRules;
	final List<TokenRule>						tokenRules;
	final Map<String, TokenType>				symbols;
	final Map<TokenType, PrefixParselet>		prefixParselets;
	final Map<TokenType, InfixEntry>			infixEntries;
	final Map<TokenType, StatementParselet>		statementParselets;
	final Set<TokenType>						headerStatementTypes;
	@Nullable
	StatementParselet							defaultStatementParselet;

	GrammarBuilder() {
		triviaRules = new ArrayList<>();
		tokenRules = new ArrayList<>();
		symbols = new LinkedHashMap<>();
		prefixParselets = new HashMap<>();
		infixEntries = new HashMap<>();
		statementParselets = new HashMap<>();
		headerStatementTypes = new HashSet<>();
	}

	GrammarBuilder(GrammarBuilder that) {
		triviaRules = new ArrayList<>(that.triviaRules);
		tokenRules = new ArrayList<>(that.tokenRules);
		symbols = new LinkedHashMap<>(that.symbols);
		prefixParselets = new HashMap<>(that.prefixParselets);
		infixEntries = new HashMap<>(that.infixEntries);
		statementParselets = new HashMap<>(that.statementParselets);
		headerStatementTypes = new HashSet<>(that.headerStatementTypes);
		defaultStatementParselet = that.defaultStatementParselet;
	}

	/**
	 * Adds token rules, e.g. for identifiers, numbers or string literals. Symbols and keywords need not be
	 * added: they are registered automatically when parselets are registered for them.
	 */
	public GrammarBuilder tokens(TokenRule... rules) {
		tokenRules.addAll(Arrays.asList(rules));
		return this;
	}

	/**
	 * Adds rules for text the tokenizer skips before each token (whitespace, comments)
	 */
	public GrammarBuilder trivia(TokenRule... rules) {
		triviaRules.addAll(Arrays.asList(rules));
		return this;
	}

	/**
	 * Returns the token type for the fixed text {@code text} (an operator, a keyword, a bracket, ...),
	 * registering a token rule for it if necessary.
	 */
	public TokenType symbol(String text) {
		return symbol(text, null);
	}

	/**
	 * Like {@link #symbol(String)}, but the token does not match if the next character satisfies
	 * {@code forbiddenNextCharacter}. If the symbol has already been registered, then its rule is replaced.
	 */
	public TokenType symbol(String text, @Nullable IntPredicate forbiddenNextCharacter) {
		TokenType type = symbols.get(text);
		if (type != null && forbiddenNextCharacter == null) {
			return type;
		}
		if (type == null) {
			type = new TokenType(text);
			symbols.put(text, type);
		} else {
			TokenType existingType = type;
			tokenRules.removeIf(rule -> rule.getType() == existingType);
		}
		tokenRules.add(TokenRules.fixedText(type, text, forbiddenNextCharacter));
		return type;
	}

	public GrammarBuilder prefix(String symbol, PrefixParselet parselet) {
		return prefix(symbol(symbol), parselet);
	}

	public GrammarBuilder prefix(TokenType tokenType, PrefixParselet parselet) {
		registerSymbolsOf(parselet);
		prefixParselets.put(tokenType, parselet);
		return this;
	}

	public GrammarBuilder infix(String symbol, int bindingPower, InfixParselet parselet) {
		return infix(symbol(symbol), bindingPower, parselet);
	}

	public GrammarBuilder infix(TokenType tokenType, int bindingPower, InfixParselet parselet) {
		registerSymbolsOf(parselet);
		infixEntries.put(tokenType, new InfixEntry(bindingPower, parselet));
		return this;
	}

	public GrammarBuilder statement(String keyword, StatementParselet parselet) {
		return statement(symbol(keyword), parselet);
	}

	public GrammarBuilder statement(TokenType tokenType, StatementParselet parselet) {
		registerSymbolsOf(parselet);
		statementParselets.put(tokenType, parselet);
		headerStatementTypes.remove(tokenType);
		return this;
	}

	/**
	 * Registers a statement that belongs to the header of a text, e.g. an import: header statements are only
	 * valid at the start of a text parsed with
	 * {@link dd.kms.zenodot.v2.core.parser.Parser#parseStatements(Grammar, String)}, before all other statements.
	 * The parselet is also called for a misplaced header statement and decides how to report it with
	 * {@link dd.kms.zenodot.v2.core.parser.Parser#isInHeader()}.
	 */
	public GrammarBuilder headerStatement(String keyword, StatementParselet parselet) {
		TokenType tokenType = symbol(keyword);
		statement(tokenType, parselet);
		headerStatementTypes.add(tokenType);
		return this;
	}

	/**
	 * Sets the parselet for statements that do not start with a token a statement parselet is registered
	 * for. Usually this parses an expression statement.
	 */
	public GrammarBuilder defaultStatement(StatementParselet parselet) {
		registerSymbolsOf(parselet);
		defaultStatementParselet = parselet;
		return this;
	}

	private void registerSymbolsOf(Object parselet) {
		if (parselet instanceof SymbolProvider) {
			for (String symbol : ((SymbolProvider) parselet).getSymbols()) {
				symbol(symbol);
			}
		}
	}

	@Nullable
	public PrefixParselet getPrefixParselet(TokenType tokenType) {
		return prefixParselets.get(tokenType);
	}

	@Nullable
	public InfixEntry getInfixEntry(TokenType tokenType) {
		return infixEntries.get(tokenType);
	}

	@Nullable
	public StatementParselet getStatementParselet(TokenType tokenType) {
		return statementParselets.get(tokenType);
	}

	@Nullable
	public StatementParselet getDefaultStatementParselet() {
		return defaultStatementParselet;
	}

	public Grammar build() {
		return new Grammar(new GrammarBuilder(this));
	}
}
