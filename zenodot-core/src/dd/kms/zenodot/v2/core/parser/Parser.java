package dd.kms.zenodot.v2.core.parser;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.eval.RunGuard;
import dd.kms.zenodot.v2.core.grammar.Grammar;
import dd.kms.zenodot.v2.core.grammar.InfixEntry;
import dd.kms.zenodot.v2.core.grammar.PrefixParselet;
import dd.kms.zenodot.v2.core.grammar.StatementParselet;
import dd.kms.zenodot.v2.core.nodes.ErrorNode;
import dd.kms.zenodot.v2.core.nodes.IncompleteOperatorNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.nodes.SequenceNode;
import dd.kms.zenodot.v2.core.tokens.Token;
import dd.kms.zenodot.v2.core.tokens.TokenContext;
import dd.kms.zenodot.v2.core.tokens.TokenType;
import dd.kms.zenodot.v2.core.tokens.Tokenizer;

import java.util.*;
import java.util.function.Function;

/**
 * Pratt parser for expressions and recursive descent parser for statements, driven by a {@link Grammar}.<br>
 * <br>
 * The parser does not stop at the first syntax error. It records the error, builds as much of the tree as
 * possible and returns the tree together with all syntax errors. Only if a text is nested too deeply, the whole tree is one
 * {@link ErrorNode}. Parselets use the methods of this class
 * to read tokens, to parse subexpressions and statements, and to report errors.
 */
public final class Parser
{
	/**
	 * Parses {@code text} as one expression
	 */
	public static ParseResult parseExpression(Grammar grammar, String text) {
		return parseExpression(grammar, text, NO_CARET);
	}

	/**
	 * Parses {@code text} as one expression to complete it at {@code caretPosition} (see {@link TokenType#CARET})
	 */
	public static ParseResult parseExpression(Grammar grammar, String text, int caretPosition) {
		return parse(grammar, text, caretPosition, null, Parser::parseExpressionText);
	}

	/**
	 * Like {@link #parseExpression(Grammar, String, int)}, but {@code guard} is checked before each token, so that a timeout or an
	 * interrupt also ends the parser: {@code RunGuard.run(timeout, guard -> Parser.parseExpression(grammar, text, -1, guard))}
	 *
	 * @param caretPosition	negative if the text is not to be completed
	 */
	public static ParseResult parseExpression(Grammar grammar, String text, int caretPosition, RunGuard guard) {
		return parse(grammar, text, caretPosition, guard, Parser::parseExpressionText);
	}

	private static Node parseExpressionText(Parser parser) {
		// an expression has no header, also not inside the block body of a lambda
		parser.headerEnded = true;
		// neither are its statements at the top level of a text
		parser.statementDepth = 1;
		return parser.parseExpression();
	}

	/**
	 * Parses {@code text} as a sequence of statements. The root of the result is a {@link SequenceNode}.
	 */
	public static ParseResult parseStatements(Grammar grammar, String text) {
		return parseStatements(grammar, text, NO_CARET);
	}

	/**
	 * Parses {@code text} as a sequence of statements to complete it at {@code caretPosition} (see {@link TokenType#CARET})
	 */
	public static ParseResult parseStatements(Grammar grammar, String text, int caretPosition) {
		return parse(grammar, text, caretPosition, null, Parser::parseStatementsText);
	}

	/**
	 * Like {@link #parseStatements(Grammar, String, int)}, but with a guard, see
	 * {@link #parseExpression(Grammar, String, int, RunGuard)}
	 *
	 * @param caretPosition	negative if the text is not to be completed
	 */
	public static ParseResult parseStatements(Grammar grammar, String text, int caretPosition, RunGuard guard) {
		return parse(grammar, text, caretPosition, guard, Parser::parseStatementsText);
	}

	private static Node parseStatementsText(Parser parser) {
		return new SequenceNode(0, parser.text.length(), parser.parseStatementsUntil());
	}

	private static ParseResult parse(Grammar grammar, String text, int caretPosition, @Nullable RunGuard guard, Function<Parser, Node> parseFunction) {
		try {
			Parser parser = new Parser(grammar, text, caretPosition, guard);
			Node root = parseFunction.apply(parser);
			parser.expectEndOfText();
			return new ParseResult(text, root, parser.getErrors());
		} catch (StackOverflowError e) {
			Diagnostic error = Diagnostic.syntaxError(0, text.length(), Diagnostics.NESTED_TOO_DEEPLY, false);
			return new ParseResult(text, new ErrorNode(0, text.length(), error.getMessage()), Collections.singletonList(error));
		}
	}

	private static final int		NO_CARET			= -1;

	/**
	 * Limits the effort of {@link #skipTo(String, String...)} for texts with many errors
	 */
	private static final int		MAX_SKIPPED_TOKENS	= 1000;

	private static final Map<String, String>	BRACKETS	= new HashMap<>();

	static {
		BRACKETS.put("(", ")");
		BRACKETS.put("[", "]");
		BRACKETS.put("{", "}");
	}

	private final Grammar			grammar;
	private final String			text;
	private final List<Diagnostic>	errors				= new ArrayList<>();
	/**
	 * The same errors, to find duplicates quickly
	 */
	private final Set<Diagnostic>	errorSet			= new HashSet<>();

	/**
	 * The errors reported by {@link #reportUnexpected(Token, String)} with what was expected, and the errors about
	 * skipped tokens. {@link #getErrors()} merges them per token.
	 */
	private final Map<Diagnostic, Expectation>	expectations		= new IdentityHashMap<>();
	private final Set<Diagnostic>				skippedTokenErrors	= Collections.newSetFromMap(new IdentityHashMap<>());
	private int						position;

	private final int				caretPosition;

	/**
	 * Ends the parser if its timeout is exceeded, {@code null} if it is not limited
	 */
	@Nullable
	private final RunGuard			guard;

	/**
	 * Set as soon as the caret token has been consumed or skipped
	 */
	private boolean					caretPassed;

	/**
	 * The last consumed token, {@code null} at the beginning
	 */
	@Nullable
	private Token					lastToken;

	/**
	 * Set as soon as a statement starts that is no header statement (see {@link #isInHeader()})
	 */
	private boolean					headerEnded;

	/**
	 * The number of statements currently being parsed: 1 inside a top-level statement
	 */
	private int						statementDepth;

	/**
	 * See {@link #setFailed(Object, int)}
	 */
	private final Map<Object, Set<Integer>>	failedAttempts	= new HashMap<>();

	/**
	 * The restriction of the expression being parsed and its operands, see {@link ParseRestriction}
	 */
	@Nullable
	private ParseRestriction		restriction;

	private int						cachedPosition		= -1;
	private TokenContext			cachedContext;
	private Token					cachedToken;

	public Parser(Grammar grammar, String text) {
		this(grammar, text, NO_CARET, null);
	}

	private Parser(Grammar grammar, String text, int caretPosition, @Nullable RunGuard guard) {
		this.grammar = grammar;
		this.text = text;
		this.caretPosition = caretPosition;
		this.guard = guard;
	}

	public Grammar getGrammar() {
		return grammar;
	}

	public String getText() {
		return text;
	}

	/**
	 * The position after the last consumed token. It may be followed by whitespace and comments.
	 */
	public int getPosition() {
		return position;
	}

	/**
	 * The end of a node that starts at {@code start} and whose last token has just been parsed. If nothing has been
	 * consumed, e.g. because the block after {@code try} is missing, then {@link #getPosition()} is before the start.
	 */
	public int endOf(int start) {
		return Math.max(start, position);
	}

	/**
	 * Sets the position, e.g. after a parselet has read raw characters. Use {@link #mark()} and
	 * {@link #reset(Mark)} for backtracking, because they also discard errors reported in between.
	 */
	public void setPosition(int position) {
		if (position < 0 || position > text.length()) {
			throw new IllegalArgumentException("Invalid position " + position);
		}
		this.position = position;
		invalidateCache();
	}

	/**
	 * Skips whitespace and comments of the default token context and returns the new position. Parselets
	 * that read raw characters call this first.
	 */
	public int skipTrivia() {
		List<Token> faultyTrivia = new ArrayList<>();
		int newPosition = Tokenizer.skipTrivia(text, position, grammar.getTokenContext(), faultyTrivia);
		reportTokenErrors(faultyTrivia);
		setPosition(newPosition);
		return newPosition;
	}

	/**
	 * Returns true if only whitespace and comments follow
	 */
	public boolean isAtEnd() {
		return peek().is(TokenType.END_OF_TEXT);
	}

	/*
	 * Tokens
	 */
	/**
	 * Returns the next token without consuming it. Whitespace and comments before it are skipped. At the end of the text, this is a
	 * token of type {@link TokenType#END_OF_TEXT}. When completing a text, it can also be a {@link TokenType#CARET} token.
	 */
	public Token peek() {
		return peek(grammar.getTokenContext());
	}

	/**
	 * Like {@link #peek()}, but reads the token with the rules of {@code context} instead of those of the grammar. Java's type
	 * arguments need this: in {@code List<List<String>>}, the {@code >>} at the end must be read as two tokens.
	 */
	public Token peek(TokenContext context) {
		if (cachedPosition == position && cachedContext == context) {
			return cachedToken;
		}
		if (guard != null) {
			// all loops and all backtracking read tokens
			guard.step(text, position);
		}
		List<Token> faultyTrivia = new ArrayList<>();
		int tokenStart = Tokenizer.skipTrivia(text, position, context, faultyTrivia);
		reportTokenErrors(faultyTrivia);
		Token token = Tokenizer.readToken(text, tokenStart, context);
		if (context == grammar.getTokenContext() && isCaretBefore(token)) {
			token = new Token(TokenType.CARET, "", caretPosition, caretPosition, null, false);
		}
		cachedPosition = position;
		cachedContext = context;
		cachedToken = token;
		return token;
	}

	/**
	 * Returns whether the caret is between the last consumed token and {@code token}, and not at a word or in a comment. After
	 * a name or a literal, only a symbol or the name of a declaration can follow, so there is nothing to complete. If
	 * an expression or a statement starts directly at the caret, then its first node is the one to complete.
	 */
	private boolean isCaretBefore(Token token) {
		if (caretPassed || caretPosition < position || caretPosition > token.getStart()) {
			return false;
		}
		if (caretPosition == token.getStart() && (isWordAt(caretPosition)
			|| grammar.getPrefixParselet(token.getType()) != null
			|| grammar.getStatementParselet(token.getType()) != null && !token.getText().equals(";"))) {
			return false;
		}
		if (isAfterNameOrLiteral()) {
			return false;
		}
		if (caretPosition == position) {
			return position == 0 || !isWordAt(position - 1);
		}
		// a letter typed at the caret must start a new token, not extend a comment
		String textWithLetter = text.substring(0, caretPosition) + "a" + text.substring(caretPosition);
		return Tokenizer.skipTrivia(textWithLetter, position, grammar.getTokenContext(), new ArrayList<>()) == caretPosition;
	}

	/**
	 * Symbols and keywords are fixed texts of the grammar. A contextual keyword has the token type of a name, but an operand
	 * or a name can follow it.
	 */
	private boolean isAfterNameOrLiteral() {
		return lastToken != null
			&& lastToken.getEnd() == position
			&& !lastToken.is(TokenType.CARET)
			&& !grammar.getSymbols().containsValue(lastToken.getType())
			&& grammar.findContextualKeyword(lastToken.getText()) == null;
	}

	private boolean isWordAt(int position) {
		return position < text.length() && Character.isJavaIdentifierPart(text.charAt(position));
	}

	/**
	 * Ignores a {@link TokenType#CARET} token at the current position. Parselets call this where the text can continue with
	 * a symbol, but not with an operand or a name, although the last token is a keyword: {@code [} may follow {@code int}.
	 * After names, literals and expressions and in {@link #expect(String)}, the parser does this itself.
	 */
	public void skipCaret() {
		if (peek().is(TokenType.CARET)) {
			caretPassed = true;
			invalidateCache();
		}
	}

	/**
	 * Consumes the next token, whatever it is, and returns it. If the token itself is faulty, e.g. an unterminated string
	 * literal, then a syntax error is reported. Use {@link #accept(String)} or {@link #expect(String)} for a certain token.
	 */
	public Token next() {
		return next(grammar.getTokenContext());
	}

	/**
	 * Like {@link #next()}, but reads the token with the rules of {@code context}, see {@link #peek(TokenContext)}
	 */
	public Token next(TokenContext context) {
		Token token = peek(context);
		consume(token);
		if (token.getError() != null) {
			reportError(token.getStart(), token.getEnd(), token.getError(), token.isIncomplete());
		}
		return token;
	}

	private void consume(Token token) {
		position = token.getEnd();
		caretPassed |= token.is(TokenType.CARET);
		lastToken = token;
		invalidateCache();
	}

	/**
	 * Returns true if the next token has the type {@code type}. A contextual keyword has the type of a name, so use
	 * {@link #isAt(String)} for it.
	 */
	public boolean isAt(TokenType type) {
		return peek().is(type);
	}

	/**
	 * Returns true if the next token is the symbol or keyword {@code symbol}
	 *
	 * @throws IllegalStateException if {@code symbol} is not registered and can therefore never be found, see
	 * {@link Grammar#checkIsToken(String)}. This also holds for the other methods that look for a symbol.
	 */
	public boolean isAt(String symbol) {
		grammar.checkIsToken(symbol);
		Token token = peek();
		return !token.is(TokenType.END_OF_TEXT) && token.getText().equals(symbol);
	}

	/**
	 * Consumes the next token if it is the symbol or keyword {@code symbol}
	 */
	public boolean accept(String symbol) {
		if (!isAt(symbol)) {
			return false;
		}
		consume(peek());
		return true;
	}

	/**
	 * Consumes the symbol or keyword {@code symbol}. If the next token is something else, then a syntax
	 * error is reported and an empty token at the current position is returned without consuming anything.
	 */
	public Token expect(String symbol) {
		skipCaret();
		Token token = peek();
		if (isAt(symbol)) {
			consume(token);
			return token;
		}
		reportUnexpected(token, "'" + symbol + "'");
		TokenType type = grammar.findSymbol(symbol);
		return new Token(type != null ? type : TokenType.UNKNOWN, "", token.getStart(), token.getStart(), null, false);
	}

	/**
	 * Consumes a token of type {@code type}. If the next token has another type, then a syntax error is
	 * reported and an empty token of type {@code type} at the current position is returned without consuming
	 * anything. {@code description} describes the expected token in the error message (e.g. "an identifier").
	 */
	public Token expect(TokenType type, String description) {
		Token token = peek();
		if (token.is(type)) {
			return next();
		}
		reportUnexpected(token, description);
		skipCaret();
		return new Token(type, "", token.getStart(), token.getStart(), null, false);
	}

	/**
	 * Skips the tokens before the next symbol or keyword {@code symbol} and reports that {@code symbol} was expected instead of
	 * the first one, so that an error does not affect the text after {@code symbol}. Parselets call this before an optional part.
	 * Example: in {@code select a from b foo where c}, {@code skipTo("where")} skips {@code foo}. For a required symbol, use
	 * {@link #expectOrSkipTo(String, String...)}, for lists {@link #continueList(String, String, String...)}.<br>
	 * <br>
	 * Text in nested parentheses, square brackets and braces is skipped as a whole. Nothing is skipped or reported if
	 * {@code symbol} is probably missing: if one of {@code stopSymbols}, a closing bracket without an opening one or the end of
	 * the text comes first, or if {@code symbol} is too far away. When completing a text, the caret is not skipped either.
	 */
	public void skipTo(String symbol, String... stopSymbols) {
		if (!isAt(symbol)) {
			trySkipTo(symbol, stopSymbols, symbol);
		}
	}

	/**
	 * Consumes the symbol or keyword {@code symbol} like {@link #expect(String)}. If something else comes first, then it is
	 * skipped under the conditions of {@link #skipTo(String, String...)}. Example: in {@code f(x y); g();}, only {@code y} is
	 * skipped with {@code expectOrSkipTo(")", ";")}, and nothing in {@code f(x; g();}.
	 */
	public Token expectOrSkipTo(String symbol, String... stopSymbols) {
		skipTo(symbol, stopSymbols);
		return expect(symbol);
	}

	/**
	 * Returns whether another element of a list follows. Parselets call this after each element: it consumes {@code separator}
	 * and returns true, or consumes {@code close} and returns false.<br>
	 * <br>
	 * If something else comes first, then it is skipped under the conditions of {@link #skipTo(String, String...)}, but only up to
	 * the next separator if there is one: {@code f(x y, z)} has the arguments {@code x} and {@code z}. If {@code close} cannot be
	 * reached, then nothing is skipped, because the separator may belong to something else, e.g. to a declaration in the next
	 * line: <code>f(x &#92;n int a, b;</code>. In this case, the missing symbol is reported and the list ends.
	 */
	public boolean continueList(String separator, String close, String... stopSymbols) {
		skipCaret();
		if (accept(separator)) {
			return true;
		}
		if (!isAt(close)) {
			Mark mark = mark();
			boolean closeFound = skipTokensTo(close, stopSymbols);
			reset(mark);
			if (closeFound) {
				if (trySkipTo(separator, new String[]{ close }, separator, close)) {
					return accept(separator);
				}
				trySkipTo(close, stopSymbols, separator, close);
			}
			if (!isAt(close)) {
				reportUnexpected(peek(), "'" + separator + "'");
			}
		}
		expect(close);
		return false;
	}

	/**
	 * Returns false without skipping or reporting anything if {@code symbol} cannot be reached
	 */
	private boolean trySkipTo(String symbol, String[] stopSymbols, String... expectedSymbols) {
		Mark mark = mark();
		Token firstToken = peek();
		for (String expectedSymbol : expectedSymbols) {
			reportUnexpected(firstToken, "'" + expectedSymbol + "'");
		}
		boolean found = skipTokensTo(symbol, stopSymbols);
		boolean caretSkipped = firstToken.getStart() <= caretPosition && caretPosition <= peek().getStart();
		if (!found || caretSkipped) {
			reset(mark);
			return false;
		}
		return true;
	}

	private boolean skipTokensTo(String symbol, String[] stopSymbols) {
		Deque<String> closingBrackets = new ArrayDeque<>();
		for (int i = 0; i < MAX_SKIPPED_TOKENS && !isAtEnd(); i++) {
			if (closingBrackets.isEmpty()) {
				if (isAt(symbol)) {
					return true;
				}
				if (Arrays.stream(stopSymbols).anyMatch(this::isAt)) {
					return false;
				}
			}
			String tokenText = next().getText();
			String closingBracket = BRACKETS.get(tokenText);
			if (closingBracket != null) {
				closingBrackets.push(closingBracket);
			} else if (BRACKETS.containsValue(tokenText) && !tokenText.equals(closingBrackets.poll())) {
				return false;
			}
		}
		return false;
	}

	/*
	 * Expressions
	 */
	/**
	 * Parses an expression. A {@link ParseRestriction} of the enclosing expression does not hold for it: parselets
	 * call this method for nested expressions, e.g. in parentheses, in arguments and in lambda bodies.
	 */
	public Node parseExpression() {
		return parseExpression((ParseRestriction) null);
	}

	/**
	 * Parses an expression in which the construct {@code restriction} is not allowed. The restriction holds for the
	 * expression and its operands, but not for nested expressions (see {@link ParseRestriction}).
	 */
	public Node parseExpression(@Nullable ParseRestriction restriction) {
		ParseRestriction enclosingRestriction = this.restriction;
		this.restriction = restriction;
		try {
			return parseExpression(0);
		} finally {
			this.restriction = enclosingRestriction;
		}
	}

	/**
	 * Returns whether the expression being parsed must not contain the construct {@code restriction}. The parselets
	 * of that construct ask this and parse something else instead.
	 */
	public boolean isRestricted(ParseRestriction restriction) {
		return this.restriction == restriction;
	}

	/**
	 * Parses an expression whose infix parselets all have a binding power greater than {@code minBindingPower}.
	 * Parselets call this method for their operands, so a {@link ParseRestriction} of the enclosing expression
	 * still holds.
	 */
	public Node parseExpression(int minBindingPower) {
		Node left = parsePrefix();
		while (true) {
			// after an operand
			skipCaret();
			Token operatorToken = peek();
			Node incompleteOperator = parseIncompleteOperator(left, operatorToken, minBindingPower);
			if (incompleteOperator != null) {
				return incompleteOperator;
			}
			Node node = parseInfix(left, operatorToken, minBindingPower);
			if (node == null) {
				return left;
			}
			left = node;
		}
	}

	private Node parsePrefix() {
		Token token = peek();
		TokenType keyword = grammar.findContextualKeyword(token.getText());
		Node node = keyword == null ? null : parsePrefix(token, keyword);
		if (node == null) {
			node = parsePrefix(token, token.getType());
		}
		return node != null ? node : missingNode(token, "an expression");
	}

	@Nullable
	private Node parsePrefix(Token token, TokenType type) {
		PrefixParselet parselet = grammar.getPrefixParselet(type);
		if (parselet == null) {
			return null;
		}
		Mark mark = mark();
		next();
		return resetIfNull(parselet.parse(this, token), mark);
	}

	/**
	 * Returns {@code null} if the expression ends before {@code token}
	 */
	@Nullable
	private Node parseInfix(Node left, Token token, int minBindingPower) {
		TokenType keyword = grammar.findContextualKeyword(token.getText());
		Node node = keyword == null ? null : parseInfix(left, token, keyword, minBindingPower);
		return node != null ? node : parseInfix(left, token, token.getType(), minBindingPower);
	}

	@Nullable
	private Node parseInfix(Node left, Token token, TokenType type, int minBindingPower) {
		InfixEntry entry = grammar.getInfixEntry(type);
		if (entry == null || entry.getBindingPower() <= minBindingPower) {
			return null;
		}
		Mark mark = mark();
		next();
		return resetIfNull(entry.getParselet().parse(this, left, token, entry.getBindingPower()), mark);
	}

	/**
	 * A parselet returns {@code null} if the text is not what it is meant for
	 */
	@Nullable
	private Node resetIfNull(@Nullable Node node, Mark mark) {
		if (node == null) {
			reset(mark);
		}
		return node;
	}

	/**
	 * A word directly before the caret or the end of the text after an operand may be an infix operator consisting of letters
	 * (e.g. {@code instanceof}) that is still being typed, even if it is already complete. Returns an
	 * {@link IncompleteOperatorNode} in that case, otherwise {@code null}. An operator
	 * is complete if nothing is missing after it, e.g. a postfix operator.
	 */
	private Node parseIncompleteOperator(Node left, Token token, int minBindingPower) {
		String word = token.getText();
		boolean mayBeIncomplete = token.getEnd() == text.length() || token.getEnd() == caretPosition;
		if (!mayBeIncomplete || word.isEmpty() || !word.chars().allMatch(Character::isLetter)) {
			return null;
		}
		List<String> candidates = new ArrayList<>();
		for (Map.Entry<String, TokenType> symbol : grammar.getSymbols().entrySet()) {
			String operator = symbol.getKey();
			InfixEntry infixEntry = grammar.getInfixEntry(symbol.getValue());
			if (operator.startsWith(word) && infixEntry != null && infixEntry.getBindingPower() > minBindingPower && operator.chars().allMatch(Character::isLetter)) {
				candidates.add(operator);
			}
		}
		if (candidates.isEmpty() || candidates.contains(word) && isCompleteOperation(left, token, minBindingPower)) {
			return null;
		}
		next();
		reportError(token.getStart(), token.getEnd(), "Incomplete operator '" + word + "'", true);
		return new IncompleteOperatorNode(left.getStart(), token.getEnd(), left, word, candidates);
	}

	private boolean isCompleteOperation(Node left, Token token, int minBindingPower) {
		Mark mark = mark();
		boolean isCompleteOperation = parseInfix(left, token, minBindingPower) != null && errors.size() == mark.numberOfErrors;
		reset(mark);
		return isCompleteOperation;
	}

	private Node missingNode(Token token, String description) {
		reportUnexpected(token, description);
		if (token.is(TokenType.END_OF_TEXT)) {
			// the incomplete enclosing nodes extend to the end of the text, which may be the caret position
			setPosition(token.getStart());
		} else if (token.is(TokenType.CARET)) {
			consume(token);
		}
		return new ErrorNode(token.getStart(), token.getStart(), "Expected " + description);
	}

	/*
	 * Statements
	 */
	/**
	 * Parses a statement with the statement parselet for the next token or, if there is none or it declines, with the default
	 * one. If the grammar has no default statement, then a syntax error is reported and an {@link ErrorNode} is returned.<br>
	 * <br>
	 * Parselets call this method for nested statements, e.g. for the body of a loop.
	 */
	public Node parseStatement() {
		Token token = peek();
		if (!grammar.isHeaderStatement(token.getType())) {
			headerEnded = true;
		}
		statementDepth++;
		// a restriction of an enclosing expression, e.g. around a lambda with a block body, does not hold for statements
		ParseRestriction enclosingRestriction = restriction;
		restriction = null;
		try {
			TokenType keyword = grammar.findContextualKeyword(token.getText());
			Node node = keyword == null ? null : parseStatement(grammar.getStatementParselet(keyword));
			if (node == null) {
				node = parseStatement(grammar.getStatementParselet(token.getType()));
			}
			if (node != null) {
				return node;
			}
			StatementParselet defaultParselet = grammar.getDefaultStatementParselet();
			if (defaultParselet == null) {
				return missingNode(token, "a statement");
			}
			node = parseStatement(defaultParselet);
			if (node == null) {
				throw new IllegalStateException("The default statement parselet returned null for the statement at " + token);
			}
			return node;
		} finally {
			statementDepth--;
			restriction = enclosingRestriction;
		}
	}

	@Nullable
	private Node parseStatement(@Nullable StatementParselet parselet) {
		if (parselet == null) {
			return null;
		}
		Mark mark = mark();
		return resetIfNull(parselet.parse(this), mark);
	}

	/**
	 * Returns whether the statement being parsed is part of the header of the text: a top-level statement that
	 * is preceded only by header statements (see
	 * {@link dd.kms.zenodot.v2.core.grammar.GrammarBuilder#headerStatement(String, StatementParselet)}).
	 * Header statements use this to report when they are misplaced.
	 */
	public boolean isInHeader() {
		return !headerEnded && statementDepth == 1;
	}

	/**
	 * Returns whether the statement being parsed is not nested in another statement. Statements that are only valid at
	 * the top level of a text use this to report when they are misplaced.
	 */
	public boolean isAtTopLevel() {
		return statementDepth == 1;
	}

	/**
	 * Parses statements until the end of the text or until one of the symbols {@code closingSymbols}, which is
	 * not consumed. If a statement cannot be parsed at all, then its first token is skipped. If several tokens in a row are
	 * skipped, then only the first one is reported.
	 */
	public List<Node> parseStatementsUntil(String... closingSymbols) {
		List<Node> statements = new ArrayList<>();
		boolean tokenSkipped = false;
		while (!isAtEnd() && Arrays.stream(closingSymbols).noneMatch(this::isAt)) {
			int positionBefore = position;
			int numberOfErrorsBefore = errors.size();
			boolean caretPassedBefore = caretPassed;
			Node statement = parseStatement();
			statements.add(statement);
			boolean skipToken = position == positionBefore && caretPassed == caretPassedBefore;
			if (skipToken && tokenSkipped) {
				discardErrors(numberOfErrorsBefore);
				next();
			} else if (skipToken) {
				reportSkippedToken(next());
			}
			tokenSkipped = skipToken;
		}
		return statements;
	}

	private void expectEndOfText() {
		Token token = peek();
		if (!token.is(TokenType.END_OF_TEXT)) {
			reportSkippedToken(token);
		}
	}

	/*
	 * Errors
	 */
	/**
	 * Reports a syntax error in the text from {@code start} (inclusive) to {@code end} (exclusive). Parsing continues, so the
	 * parselet still has to return a node. Use {@link #reportUnexpected(Token, String)} if a certain token is missing.
	 */
	public void reportError(int start, int end, String message) {
		reportError(start, end, message, false);
	}

	/**
	 * See {@link Diagnostic#isIncomplete()} for the meaning of {@code incomplete}
	 */
	public void reportError(int start, int end, String message, boolean incomplete) {
		addError(Diagnostic.syntaxError(start, end, message, incomplete));
	}

	/**
	 * Reports that {@code expectedDescription} was expected, but {@code foundToken} was found. Several such errors at
	 * the same token are merged, e.g. into "Expected an expression or ']'".
	 */
	public void reportUnexpected(Token foundToken, String expectedDescription) {
		Diagnostic diagnostic = createUnexpectedError(foundToken, Collections.singletonList(expectedDescription));
		if (addError(diagnostic)) {
			expectations.put(diagnostic, new Expectation(foundToken, expectedDescription));
		}
	}

	/**
	 * A token that no parselet could use is skipped. If an error already says what was expected instead, then the
	 * error for the skipped token is dropped by {@link #getErrors()}.
	 */
	private void reportSkippedToken(Token token) {
		Diagnostic diagnostic = Diagnostic.syntaxError(token.getStart(), token.getEnd(), "Unexpected " + token, false);
		if (addError(diagnostic)) {
			skippedTokenErrors.add(diagnostic);
		}
	}

	private boolean addError(Diagnostic diagnostic) {
		if (!errorSet.add(diagnostic)) {
			return false;
		}
		errors.add(diagnostic);
		return true;
	}

	private Diagnostic createUnexpectedError(Token foundToken, List<String> expectedDescriptions) {
		boolean atEnd = foundToken.is(TokenType.END_OF_TEXT);
		String message = "Expected " + joinAlternatives(expectedDescriptions) + (atEnd ? "" : ", but found " + foundToken);
		return Diagnostic.syntaxError(foundToken.getStart(), foundToken.getEnd(), message, atEnd);
	}

	private static String joinAlternatives(List<String> alternatives) {
		int n = alternatives.size();
		return n == 1
			? alternatives.get(0)
			: String.join(", ", alternatives.subList(0, n - 1)) + " or " + alternatives.get(n - 1);
	}

	/**
	 * Returns the syntax errors reported so far. Per token, the errors of {@link #reportUnexpected(Token, String)}
	 * are merged into one at the place of the first, and an error for skipping the token is dropped if such an error
	 * exists.<br>
	 * <br>
	 * Example: {@code new int[} gives "Expected an expression or ']'" instead of two errors.
	 */
	public List<Diagnostic> getErrors() {
		Map<List<Integer>, List<String>> expectedByRange = new HashMap<>();
		for (Diagnostic error : errors) {
			Expectation expectation = expectations.get(error);
			if (expectation != null) {
				List<String> descriptions = expectedByRange.computeIfAbsent(getRange(error), range -> new ArrayList<>());
				if (!descriptions.contains(expectation.description)) {
					descriptions.add(expectation.description);
				}
			}
		}
		List<Diagnostic> mergedErrors = new ArrayList<>();
		Set<List<Integer>> mergedRanges = new HashSet<>();
		for (Diagnostic error : errors) {
			List<Integer> range = getRange(error);
			List<String> descriptions = expectedByRange.get(range);
			Expectation expectation = expectations.get(error);
			if (descriptions == null) {
				mergedErrors.add(error);
			} else if (expectation != null) {
				if (mergedRanges.add(range)) {
					mergedErrors.add(descriptions.size() == 1 ? error : createUnexpectedError(expectation.foundToken, descriptions));
				}
			} else if (!skippedTokenErrors.contains(error)) {
				mergedErrors.add(error);
			}
		}
		return mergedErrors;
	}

	private static List<Integer> getRange(Diagnostic error) {
		return Arrays.asList(error.getStart(), error.getEnd());
	}

	/**
	 * Returns whether an error has been reported so far. A parselet can use this to avoid follow-up errors.
	 */
	public boolean hasErrors() {
		return !errors.isEmpty();
	}

	private void reportTokenErrors(List<Token> faultyTokens) {
		for (Token token : faultyTokens) {
			reportError(token.getStart(), token.getEnd(), token.getError(), token.isIncomplete());
		}
	}

	/*
	 * Backtracking
	 */
	/**
	 * Returns the current state of the parser. With {@link #reset(Mark)}, a parselet can go back to it after it has tried to parse
	 * the text in one way, and then try another one. A parselet that declines by returning {@code null} need not do this: the
	 * parser resets its state itself.
	 */
	public Mark mark() {
		return new Mark(position, errors.size(), headerEnded, caretPassed, lastToken);
	}

	/**
	 * Goes back to the position of {@code mark} and discards all errors reported since then
	 */
	public void reset(Mark mark) {
		discardErrors(mark.numberOfErrors);
		headerEnded = mark.headerEnded;
		caretPassed = mark.caretPassed;
		lastToken = mark.lastToken;
		setPosition(mark.position);
	}

	/**
	 * Remembers that the text at {@code position} cannot be parsed in a certain way, so that a parselet need not try it again, see
	 * {@link #hasFailed(Object, int)}. This limits the effort if such attempts are nested in each other. {@link #reset(Mark)} keeps
	 * this information, so the failure must only depend on the text and the position.
	 *
	 * @param attempt	identifies what has been tried, e.g. a constant of the grammar
	 */
	public void setFailed(Object attempt, int position) {
		failedAttempts.computeIfAbsent(attempt, key -> new HashSet<>()).add(position);
	}

	/**
	 * Returns whether {@link #setFailed(Object, int)} has been called with these arguments
	 */
	public boolean hasFailed(Object attempt, int position) {
		return failedAttempts.getOrDefault(attempt, Collections.emptySet()).contains(position);
	}

	/**
	 * Keeps the first {@code numberOfErrors} errors
	 */
	private void discardErrors(int numberOfErrors) {
		while (errors.size() > numberOfErrors) {
			errorSet.remove(errors.remove(errors.size() - 1));
		}
	}

	private void invalidateCache() {
		cachedPosition = -1;
	}

	private static final class Expectation
	{
		final Token		foundToken;
		final String	description;

		Expectation(Token foundToken, String description) {
			this.foundToken = foundToken;
			this.description = description;
		}
	}

	/**
	 * A parser state to return to with {@link #reset(Mark)}
	 */
	public static final class Mark
	{
		private final int		position;
		private final int		numberOfErrors;
		private final boolean	headerEnded;
		private final boolean	caretPassed;
		@Nullable
		private final Token		lastToken;

		private Mark(int position, int numberOfErrors, boolean headerEnded, boolean caretPassed, @Nullable Token lastToken) {
			this.lastToken = lastToken;
			this.caretPassed = caretPassed;
			this.headerEnded = headerEnded;
			this.position = position;
			this.numberOfErrors = numberOfErrors;
		}

		public int getPosition() {
			return position;
		}
	}
}
