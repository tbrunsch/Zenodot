package dd.kms.zenodot.v2.core.grammar;

import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.Token;

/**
 * Parses the continuation of an already parsed expression {@code left} that starts with a certain token:
 * binary operators, {@code .}, {@code (} for calls, {@code [} for array access, postfix operators, ...
 * The parser has already consumed {@code token} when calling the parselet.<br>
 * <br>
 * The parselet is registered with a binding power. The parser only applies it if its binding power is
 * higher than the binding power the current expression is parsed with. A left-associative binary operator
 * parses its right operand with its own binding power, a right-associative one with its binding power
 * minus 1.
 */
@FunctionalInterface
public interface InfixParselet
{
	Node parse(Parser parser, Node left, Token token, int bindingPower);
}
