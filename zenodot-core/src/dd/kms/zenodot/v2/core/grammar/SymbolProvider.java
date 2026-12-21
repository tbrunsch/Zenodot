package dd.kms.zenodot.v2.core.grammar;

import java.util.Collection;

/**
 * Implemented by parselets that need symbols besides the one they are registered for, e.g. the separators
 * and the closing bracket of a call. {@link GrammarBuilder} registers these symbols when the parselet is
 * registered, so the tokenizer recognizes them.
 */
public interface SymbolProvider
{
	Collection<String> getSymbols();
}
