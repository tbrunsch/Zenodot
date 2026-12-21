package dd.kms.zenodot.v2.core.grammar;

import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parser.Parser;

/**
 * Parses a statement. Statement parselets are registered by their leading token ({@code if}, {@code while},
 * {@code {}, ...). The leading token has <b>not</b> been consumed yet when the parselet is called, so the
 * default statement parselet (used if no other one is registered for the token) has the same signature.
 */
@FunctionalInterface
public interface StatementParselet
{
	Node parse(Parser parser);
}
