package dd.kms.zenodot.v2.core.parser;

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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Pratt parser for expressions and recursive descent parser for statements, driven by a {@link Grammar}.<br>
 * <br>
 * The parser does not stop at the first syntax error. It records the error, builds as much of the tree as
 * possible and returns the tree together with all syntax errors. Parselets use the methods of this class
 * to read tokens, to parse subexpressions and statements, and to report errors.
 */
public final class Parser
{
	/**
	 * Parses {@code text} as one expression
	 */
	public static ParseResult parseExpression(Grammar grammar, String text) {
		Parser parser = new Parser(grammar, text);
		Node root = parser.parseExpression();
		parser.expectEndOfText();
		return new ParseResult(text, root, parser.errors);
	}

	/**
	 * Parses {@code text} as a sequence of statements. The root of the result is a {@link SequenceNode}.
	 */
	public static ParseResult parseStatements(Grammar grammar, String text) {
		Parser parser = new Parser(grammar, text);
		List<Node> statements = parser.parseStatementsUntil(null);
		parser.expectEndOfText();
		Node root = new SequenceNode(0, text.length(), statements);
		return new ParseResult(text, root, parser.errors);
	}

	private final Grammar			grammar;
	private final String			text;
	private final List<Diagnostic>	errors				= new ArrayList<>();
	private int						position;

	private int						cachedPosition		= -1;
	private TokenContext			cachedContext;
	private Token					cachedToken;

	public Parser(Grammar grammar, String text) {
		this.grammar = grammar;
		this.text = text;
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

	public boolean isAtEnd() {
		return peek().is(TokenType.END_OF_TEXT);
	}

	/*
	 * Tokens
	 */
	public Token peek() {
		return peek(grammar.getTokenContext());
	}

	public Token peek(TokenContext context) {
		if (cachedPosition == position && cachedContext == context) {
			return cachedToken;
		}
		List<Token> faultyTrivia = new ArrayList<>();
		int tokenStart = Tokenizer.skipTrivia(text, position, context, faultyTrivia);
		reportTokenErrors(faultyTrivia);
		Token token = Tokenizer.readToken(text, tokenStart, context);
		cachedPosition = position;
		cachedContext = context;
		cachedToken = token;
		return token;
	}

	public Token next() {
		return next(grammar.getTokenContext());
	}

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
		invalidateCache();
	}

	public boolean isAt(TokenType type) {
		return peek().is(type);
	}

	/**
	 * Returns true if the next token is the symbol or keyword {@code symbol}
	 */
	public boolean isAt(String symbol) {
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
		return new Token(type, "", token.getStart(), token.getStart(), null, false);
	}

	/*
	 * Expressions
	 */
	public Node parseExpression() {
		return parseExpression(0);
	}

	/**
	 * Parses an expression whose infix parselets all have a binding power greater than {@code minBindingPower}
	 */
	public Node parseExpression(int minBindingPower) {
		Token token = peek();
		PrefixParselet prefixParselet = grammar.getPrefixParselet(token.getType());
		Node left;
		if (prefixParselet == null) {
			left = missingExpression(token);
		} else {
			next();
			left = prefixParselet.parse(this, token);
		}
		while (true) {
			Token operatorToken = peek();
			Node incompleteOperator = parseIncompleteOperator(left, operatorToken, minBindingPower);
			if (incompleteOperator != null) {
				return incompleteOperator;
			}
			InfixEntry infixEntry = grammar.getInfixEntry(operatorToken.getType());
			if (infixEntry == null || infixEntry.getBindingPower() <= minBindingPower) {
				return left;
			}
			next();
			left = infixEntry.getParselet().parse(this, left, operatorToken, infixEntry.getBindingPower());
		}
	}

	/**
	 * A word directly at the end of the text after an operand may be an infix operator consisting of letters
	 * (e.g. {@code instanceof}) that is still being typed, even if it is already complete. Returns an
	 * {@link IncompleteOperatorNode} in that case, otherwise {@code null}.
	 */
	private Node parseIncompleteOperator(Node left, Token token, int minBindingPower) {
		String word = token.getText();
		if (token.getEnd() != text.length() || word.isEmpty() || !word.chars().allMatch(Character::isLetter)) {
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
		if (candidates.isEmpty()) {
			return null;
		}
		next();
		reportError(token.getStart(), token.getEnd(), "Incomplete operator '" + word + "'", true);
		return new IncompleteOperatorNode(left.getStart(), token.getEnd(), left, word, candidates);
	}

	private Node missingExpression(Token token) {
		reportUnexpected(token, "an expression");
		if (token.is(TokenType.END_OF_TEXT)) {
			// the incomplete enclosing nodes extend to the end of the text, which may be the caret position
			setPosition(token.getStart());
		}
		return new ErrorNode(token.getStart(), token.getStart(), "Expected an expression");
	}

	/*
	 * Statements
	 */
	public Node parseStatement() {
		Token token = peek();
		StatementParselet parselet = grammar.getStatementParselet(token.getType());
		if (parselet == null) {
			parselet = grammar.getDefaultStatementParselet();
		}
		if (parselet == null) {
			throw new IllegalStateException("The grammar does not define how to parse statements");
		}
		return parselet.parse(this);
	}

	/**
	 * Parses statements until the end of the text or until the symbol {@code closingSymbol}, which is not
	 * consumed. If a statement cannot be parsed at all, then its first token is skipped.
	 */
	public List<Node> parseStatementsUntil(String closingSymbol) {
		List<Node> statements = new ArrayList<>();
		while (!isAtEnd() && (closingSymbol == null || !isAt(closingSymbol))) {
			int positionBefore = position;
			Node statement = parseStatement();
			statements.add(statement);
			if (position == positionBefore) {
				Token skippedToken = next();
				reportError(skippedToken.getStart(), skippedToken.getEnd(), "Unexpected " + skippedToken, false);
			}
		}
		return statements;
	}

	private void expectEndOfText() {
		Token token = peek();
		if (!token.is(TokenType.END_OF_TEXT)) {
			reportError(token.getStart(), token.getEnd(), "Unexpected " + token, false);
		}
	}

	/*
	 * Errors
	 */
	public void reportError(int start, int end, String message) {
		reportError(start, end, message, false);
	}

	/**
	 * See {@link Diagnostic#isIncomplete()} for the meaning of {@code incomplete}
	 */
	public void reportError(int start, int end, String message, boolean incomplete) {
		Diagnostic diagnostic = Diagnostic.syntaxError(start, end, message, incomplete);
		if (!errors.contains(diagnostic)) {
			errors.add(diagnostic);
		}
	}

	/**
	 * Reports that {@code expectedDescription} was expected, but {@code foundToken} was found
	 */
	public void reportUnexpected(Token foundToken, String expectedDescription) {
		boolean atEnd = foundToken.is(TokenType.END_OF_TEXT);
		String message = "Expected " + expectedDescription + (atEnd ? "" : ", but found " + foundToken);
		reportError(foundToken.getStart(), foundToken.getEnd(), message, atEnd);
	}

	public List<Diagnostic> getErrors() {
		return errors;
	}

	private void reportTokenErrors(List<Token> faultyTokens) {
		for (Token token : faultyTokens) {
			reportError(token.getStart(), token.getEnd(), token.getError(), token.isIncomplete());
		}
	}

	/*
	 * Backtracking
	 */
	public Mark mark() {
		return new Mark(position, errors.size());
	}

	public void reset(Mark mark) {
		while (errors.size() > mark.numberOfErrors) {
			errors.remove(errors.size() - 1);
		}
		setPosition(mark.position);
	}

	private void invalidateCache() {
		cachedPosition = -1;
	}

	/**
	 * A parser state to return to with {@link #reset(Mark)}
	 */
	public static final class Mark
	{
		private final int	position;
		private final int	numberOfErrors;

		private Mark(int position, int numberOfErrors) {
			this.position = position;
			this.numberOfErrors = numberOfErrors;
		}

		public int getPosition() {
			return position;
		}
	}
}
