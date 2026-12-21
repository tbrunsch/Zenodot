package dd.kms.zenodot.v2.java.api;

import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;

/**
 * An extension adds syntax (token rules and parselets) and semantics (node handlers, completion providers,
 * tags). It may add only some of these, e.g. only tags.
 */
@FunctionalInterface
public interface ZenodotExtension
{
	void configure(GrammarBuilder grammar, ResolverBuilder resolver);
}
