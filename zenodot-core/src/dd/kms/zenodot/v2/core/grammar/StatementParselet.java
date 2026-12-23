package dd.kms.zenodot.v2.core.grammar;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parser.Parser;

/**
 * Parses a statement. Statement parselets are registered by their leading token ({@code if}, {@code while},
 * {@code {}, ...). The leading token has <b>not</b> been consumed yet when the parselet is called, so the
 * default statement parselet (used if no other one is registered for the token) has the same signature.<br>
 * <br>
 * A parselet returns {@code null} if the text is not what it is meant for. The parser then resets its state and tries the
 * parselet that was registered for the token before, if any, and then the default one, which must not return {@code null}.
 */
@FunctionalInterface
public interface StatementParselet
{
	@Nullable
	Node parse(Parser parser);
}
