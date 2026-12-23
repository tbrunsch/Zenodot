package dd.kms.zenodot.v2.core.grammar;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.Token;

/**
 * Parses an expression that starts with a certain token: a literal, a name, {@code (}, a unary operator, ...
 * The parser has already consumed {@code token} when calling the parselet.<br>
 * <br>
 * A parselet returns {@code null} if the text is not what it is meant for. The parser then resets its state and tries the
 * parselet that was registered for the token before, if any.
 */
@FunctionalInterface
public interface PrefixParselet
{
	@Nullable
	Node parse(Parser parser, Token token);
}
