package dd.kms.zenodot.v2.core.grammar;

import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.Token;

/**
 * Parses an expression that starts with a certain token: a literal, a name, {@code (}, a unary operator, ...
 * The parser has already consumed {@code token} when calling the parselet.
 */
@FunctionalInterface
public interface PrefixParselet
{
	Node parse(Parser parser, Token token);
}
