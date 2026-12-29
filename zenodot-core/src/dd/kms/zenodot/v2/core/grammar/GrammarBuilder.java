package dd.kms.zenodot.v2.core.grammar;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.TokenRule;
import dd.kms.zenodot.v2.core.tokens.TokenRules;
import dd.kms.zenodot.v2.core.tokens.TokenType;

import java.util.*;
import java.util.function.IntPredicate;
import java.util.function.Supplier;

/**
 * Builder for {@link Grammar}. A parselet registered for a token that already has one comes first. If it returns
 * {@code null}, the old one is asked, so an extension can add cases to existing syntax. For infix parselets, this requires the
 * same binding power; otherwise, the new parselet replaces the old one.
 */
public final class GrammarBuilder
{
	final List<TokenRule>						triviaRules;
	final List<TokenRule>						tokenRules;
	final Map<String, TokenType>				symbols;
	/**
	 * The conditions of {@link #symbol(String, IntPredicate)}
	 */
	final Map<String, IntPredicate>				forbiddenNextCharacters;
	final Set<String>							contextualKeywords;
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
		forbiddenNextCharacters = new HashMap<>();
		contextualKeywords = new HashSet<>();
		prefixParselets = new HashMap<>();
		infixEntries = new HashMap<>();
		statementParselets = new HashMap<>();
		headerStatementTypes = new HashSet<>();
	}

	GrammarBuilder(GrammarBuilder that) {
		triviaRules = new ArrayList<>(that.triviaRules);
		tokenRules = new ArrayList<>(that.tokenRules);
		symbols = new LinkedHashMap<>(that.symbols);
		forbiddenNextCharacters = new HashMap<>(that.forbiddenNextCharacters);
		contextualKeywords = new HashSet<>(that.contextualKeywords);
		prefixParselets = new HashMap<>(that.prefixParselets);
		infixEntries = new HashMap<>(that.infixEntries);
		statementParselets = new HashMap<>(that.statementParselets);
		headerStatementTypes = new HashSet<>(that.headerStatementTypes);
		defaultStatementParselet = that.defaultStatementParselet;
	}

	/**
	 * Adds token rules, e.g. for identifiers, numbers or string literals. Symbols and keywords need not be
	 * added: they are registered automatically when parselets are registered for them. See {@link TokenRule} for the rule that is
	 * used if several match.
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
	 * registering a token rule for it if necessary. A keyword registered this way is reserved in the whole text.
	 *
	 * @throws IllegalStateException if {@code text} is a contextual keyword, because it would no longer be a valid name. Register
	 * parselets for the token type that {@link #contextualKeyword(String)} returns.
	 */
	public TokenType symbol(String text) {
		return symbol(text, null);
	}

	/**
	 * Like {@link #symbol(String)}, but the token does not match if the next character satisfies
	 * {@code forbiddenNextCharacter}. If the symbol has already been registered with another condition, then both apply: the token does
	 * not match if one of them forbids the next character. So two extensions can register the same symbol.
	 *
	 * @throws IllegalStateException if {@code text} is a contextual keyword, see {@link #symbol(String)}
	 */
	public TokenType symbol(String text, @Nullable IntPredicate forbiddenNextCharacter) {
		if (contextualKeywords.contains(text)) {
			throw new IllegalStateException("'" + text + "' is a contextual keyword and must remain a valid name. Register parselets for the token type returned by GrammarBuilder.contextualKeyword(\"" + text + "\") instead of the text.");
		}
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
		if (forbiddenNextCharacter != null) {
			forbiddenNextCharacters.merge(text, forbiddenNextCharacter, IntPredicate::or);
		}
		tokenRules.add(TokenRules.fixedText(type, text, forbiddenNextCharacters.get(text)));
		return type;
	}

	/**
	 * Returns the token type for a word that is only a keyword where a parselet registered for it accepts the text. It
	 * remains a name everywhere else: with the statement {@code unit "km";}, {@code int unit = 1;} is still valid if the
	 * parselet returns {@code null} unless a string follows. The parselet gets the token with its normal type, usually an
	 * identifier. If {@code keyword} has already been registered as symbol, then it remains a reserved keyword.
	 */
	public TokenType contextualKeyword(String keyword) {
		return symbols.computeIfAbsent(keyword, k -> {
			contextualKeywords.add(k);
			return new TokenType(k);
		});
	}

	/**
	 * Like {@link #prefix(TokenType, PrefixParselet)} for the symbol or keyword {@code symbol}, which is registered if necessary
	 */
	public GrammarBuilder prefix(String symbol, PrefixParselet parselet) {
		return prefix(symbol(symbol), parselet);
	}

	/**
	 * Registers how to parse an expression that starts with a token of type {@code tokenType}: where the parser expects an
	 * expression and finds such a token, it calls {@code parselet}.<br>
	 * <br>
	 * The same token can also have an infix parselet: {@code -} is a sign where an expression is expected, and a subtraction
	 * after an expression.
	 */
	public GrammarBuilder prefix(TokenType tokenType, PrefixParselet parselet) {
		registerSymbolsOf(parselet);
		PrefixParselet oldParselet = prefixParselets.get(tokenType);
		prefixParselets.put(tokenType, oldParselet == null ? parselet : (parser, token) -> firstOf(parser,
			() -> parselet.parse(parser, token),
			() -> oldParselet.parse(parser, token)));
		return this;
	}

	/**
	 * Like {@link #infix(TokenType, int, InfixParselet)} for the symbol or keyword {@code symbol}, which is registered if necessary
	 */
	public GrammarBuilder infix(String symbol, int bindingPower, InfixParselet parselet) {
		return infix(symbol(symbol), bindingPower, parselet);
	}

	/**
	 * Registers how a token of type {@code tokenType} continues an expression: where the parser has parsed an expression and finds
	 * such a token, it calls {@code parselet} with that expression. The result is an expression again, which the next token can
	 * continue. The expression ends at the first token that cannot continue it.<br>
	 * <br>
	 * Example: {@code *} has a higher binding power than {@code +}. In {@code 2 * x + 1}, the right operand of {@code *} therefore
	 * ends before {@code +}, and in {@code 1 + 2 * x}, the right operand of {@code +} is {@code 2 * x}.
	 *
	 * @param bindingPower	How strongly the token binds its operands, must be positive. See {@link InfixParselet}.
	 */
	public GrammarBuilder infix(TokenType tokenType, int bindingPower, InfixParselet parselet) {
		registerSymbolsOf(parselet);
		InfixEntry oldEntry = infixEntries.get(tokenType);
		boolean replace = oldEntry == null || oldEntry.getBindingPower() != bindingPower;
		infixEntries.put(tokenType, new InfixEntry(bindingPower, replace ? parselet : (parser, left, token, power) -> firstOf(parser,
			() -> parselet.parse(parser, left, token, power),
			() -> oldEntry.getParselet().parse(parser, left, token, power))));
		return this;
	}

	/**
	 * Like {@link #statement(TokenType, StatementParselet)} for the symbol or keyword {@code keyword}, which is registered if necessary
	 */
	public GrammarBuilder statement(String keyword, StatementParselet parselet) {
		return statement(symbol(keyword), parselet);
	}

	/**
	 * Registers how to parse a statement that starts with a token of type {@code tokenType}. In contrast to the other parselets,
	 * {@code parselet} has to consume this token itself.
	 */
	public GrammarBuilder statement(TokenType tokenType, StatementParselet parselet) {
		registerSymbolsOf(parselet);
		StatementParselet oldParselet = statementParselets.get(tokenType);
		statementParselets.put(tokenType, oldParselet == null ? parselet : parser -> firstOf(parser,
			() -> parselet.parse(parser),
			() -> oldParselet.parse(parser)));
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
	 * for. Usually this parses an expression statement. Without a default parselet, such a statement is a syntax error.
	 */
	public GrammarBuilder defaultStatement(StatementParselet parselet) {
		registerSymbolsOf(parselet);
		defaultStatementParselet = parselet;
		return this;
	}

	/**
	 * Returns the result of {@code newParselet} or, if that is {@code null}, of {@code oldParselet}
	 */
	@Nullable
	private static Node firstOf(Parser parser, Supplier<Node> newParselet, Supplier<Node> oldParselet) {
		Parser.Mark mark = parser.mark();
		Node node = newParselet.get();
		if (node != null) {
			return node;
		}
		parser.reset(mark);
		return oldParselet.get();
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

	private void checkTokenRules() {
		Set<TokenType> tokenTypes = new LinkedHashSet<>(prefixParselets.keySet());
		tokenTypes.addAll(infixEntries.keySet());
		tokenTypes.addAll(statementParselets.keySet());
		tokenRules.forEach(rule -> tokenTypes.remove(rule.getType()));
		// they are read with the rule for names
		contextualKeywords.forEach(keyword -> tokenTypes.remove(symbols.get(keyword)));
		// the tokenizer and the parser create them without a rule
		tokenTypes.removeAll(Arrays.asList(TokenType.UNKNOWN, TokenType.CARET, TokenType.END_OF_TEXT));
		if (!tokenTypes.isEmpty()) {
			throw new IllegalStateException("There are parselets, but no token rules for these token types: " + tokenTypes + ". The language must call GrammarBuilder.tokens() for them.");
		}
	}

	/**
	 * Returns a grammar with everything registered so far. Later changes of this builder do not affect it.
	 *
	 * @throws IllegalStateException if a parselet is registered for a token type without a token rule, e.g. because the call of
	 * {@link #tokens(TokenRule...)} for identifiers is missing
	 */
	public Grammar build() {
		checkTokenRules();
		return new Grammar(new GrammarBuilder(this));
	}
}
