package dd.kms.zenodot.v2.core.parselets;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.grammar.InfixParselet;
import dd.kms.zenodot.v2.core.grammar.PrefixParselet;
import dd.kms.zenodot.v2.core.grammar.StatementParselet;
import dd.kms.zenodot.v2.core.grammar.SymbolProvider;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.Token;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;

/**
 * Generic parselets for simple languages: literals, names, parentheses, calls and expression statements.
 * Operators are in {@link dd.kms.zenodot.v2.core.operators.OperatorParselets}.
 */
public final class Parselets
{
	/**
	 * Creates a {@link LiteralNode} whose value is computed from the token text. If {@code converter} throws
	 * an exception, then an error is reported and the value is {@code null}.
	 */
	public static PrefixParselet literal(Function<String, ?> converter) {
		return (parser, token) -> {
			Object value;
			try {
				value = converter.apply(token.getText());
			} catch (RuntimeException e) {
				if (token.getError() == null) {
					// otherwise, the tokenizer has already reported the problem
					parser.reportError(token.getStart(), token.getEnd(), "Invalid literal " + token + ": " + e.getMessage());
				}
				value = null;
			}
			return new LiteralNode(token.getStart(), token.getEnd(), token.getText(), value);
		};
	}

	/**
	 * Creates a {@link LiteralNode} with a fixed value, e.g. for keywords like {@code true}
	 */
	public static PrefixParselet constant(@Nullable Object value) {
		return (parser, token) -> new LiteralNode(token.getStart(), token.getEnd(), token.getText(), value);
	}

	/**
	 * Creates a {@link NameNode} from the token text
	 */
	public static PrefixParselet name() {
		return (parser, token) -> new NameNode(token.getStart(), token.getEnd(), token.getText());
	}

	/**
	 * Parses an expression followed by {@code close}. Register it for the opening bracket.
	 */
	public static PrefixParselet parentheses(String close) {
		return new ParenthesesParselet(close);
	}

	/**
	 * Parses a call introduced by a keyword, e.g. {@code if(c;e1;e2)} with {@code open = "("},
	 * {@code separator = ";"} and {@code close = ")"}. Register it for the keyword.
	 */
	public static PrefixParselet keywordCall(String open, String separator, String close) {
		return new KeywordCallParselet(open, separator, close);
	}

	/**
	 * Parses the arguments of a call {@code f(a, b)} after the callee. Register it for the opening bracket.
	 */
	public static InfixParselet call(String separator, String close) {
		return new CallParselet(separator, close);
	}

	/**
	 * Parses an expression statement. If {@code terminator} is not null, then the statement must end with it.
	 */
	public static StatementParselet expressionStatement(@Nullable String terminator) {
		return new ExpressionStatementParselet(terminator);
	}

	/**
	 * Parses a list of expressions separated by {@code separator} up to and including {@code close}. The
	 * opening bracket must already have been consumed. See {@link Parser#continueList(String, String, String...)} for errors and
	 * {@code stopSymbols}.
	 */
	public static List<Node> parseList(Parser parser, String separator, String close, String... stopSymbols) {
		List<Node> elements = new ArrayList<>();
		if (parser.accept(close)) {
			return elements;
		}
		do {
			elements.add(parser.parseExpression());
		} while (parser.continueList(separator, close, stopSymbols));
		return elements;
	}

	/**
	 * Like {@link #parseList}, but the result also knows where the arguments are separated
	 */
	public static ArgumentList parseArgumentList(Parser parser, String separator, String close, String... stopSymbols) {
		int start = parser.getPosition();
		List<Node> arguments = new ArrayList<>();
		List<Integer> separatorEnds = new ArrayList<>();
		if (parser.accept(close)) {
			return new ArgumentList(arguments, start, parser.getPosition() - close.length(), separatorEnds);
		}
		while (true) {
			arguments.add(parser.parseExpression());
			int argumentEnd = parser.getPosition();
			if (!parser.continueList(separator, close, stopSymbols)) {
				boolean closed = parser.getPosition() > argumentEnd && parser.getText().startsWith(close, parser.getPosition() - close.length());
				return new ArgumentList(arguments, start, closed ? parser.getPosition() - close.length() : Integer.MAX_VALUE, separatorEnds);
			}
			separatorEnds.add(parser.getPosition());
		}
	}

	private static class ParenthesesParselet implements PrefixParselet, SymbolProvider
	{
		private final String	close;

		ParenthesesParselet(String close) {
			this.close = close;
		}

		@Override
		public Node parse(Parser parser, Token token) {
			Node expression = parser.parseExpression();
			parser.expectOrSkipTo(close);
			return new ParenthesizedNode(token.getStart(), parser.getPosition(), expression);
		}

		@Override
		public Collection<String> getSymbols() {
			return Arrays.asList(close);
		}
	}

	private static class KeywordCallParselet implements PrefixParselet, SymbolProvider
	{
		private final String	open;
		private final String	separator;
		private final String	close;

		KeywordCallParselet(String open, String separator, String close) {
			this.open = open;
			this.separator = separator;
			this.close = close;
		}

		@Override
		public Node parse(Parser parser, Token token) {
			NameNode callee = new NameNode(token.getStart(), token.getEnd(), token.getText());
			parser.expect(open);
			List<Node> arguments = parseList(parser, separator, close);
			return new CallNode(token.getStart(), parser.getPosition(), callee, arguments);
		}

		@Override
		public Collection<String> getSymbols() {
			return Arrays.asList(open, separator, close);
		}
	}

	private static class CallParselet implements InfixParselet, SymbolProvider
	{
		private final String	separator;
		private final String	close;

		CallParselet(String separator, String close) {
			this.separator = separator;
			this.close = close;
		}

		@Override
		public Node parse(Parser parser, Node left, Token token, int bindingPower) {
			List<Node> arguments = parseList(parser, separator, close);
			return new CallNode(left.getStart(), parser.getPosition(), left, arguments);
		}

		@Override
		public Collection<String> getSymbols() {
			return Arrays.asList(separator, close);
		}
	}

	private static class ExpressionStatementParselet implements StatementParselet, SymbolProvider
	{
		@Nullable
		private final String	terminator;

		ExpressionStatementParselet(@Nullable String terminator) {
			this.terminator = terminator;
		}

		@Override
		public Node parse(Parser parser) {
			int start = parser.peek().getStart();
			Node expression = parser.parseExpression();
			if (terminator != null) {
				parser.expect(terminator);
			}
			return new ExpressionStatementNode(start, Math.max(start, parser.getPosition()), expression);
		}

		@Override
		public Collection<String> getSymbols() {
			return terminator != null ? Arrays.asList(terminator) : Arrays.asList();
		}
	}
}
