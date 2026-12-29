package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parser.ParseResult;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.eval.Expectation;
import dd.kms.zenodot.v2.java.api.eval.Value;

/**
 * A parsed text together with everything its evaluation depends on. Several runs can work on it, e.g. an analysis and the execution
 * that follows, which then uses what the analysis has resolved.
 */
final class ParsedText
{
	final ParseResult		parseResult;

	/**
	 * Whether the text consists of statements rather than of an expression
	 */
	final boolean			code;
	final Value				thisValue;
	final Variables			variables;

	/**
	 * What the user of the parser expects as result
	 */
	final Expectation		expectation;
	final ResolutionCache	cache;

	ParsedText(ParseResult parseResult, boolean code, Value thisValue, Variables variables, Expectation expectation) {
		this(parseResult, code, thisValue, variables, expectation, new ResolutionCache());
	}

	private ParsedText(ParseResult parseResult, boolean code, Value thisValue, Variables variables, Expectation expectation, ResolutionCache cache) {
		this.parseResult = parseResult;
		this.code = code;
		this.thisValue = thisValue;
		this.variables = variables;
		this.expectation = expectation;
		this.cache = cache;
	}

	/**
	 * Returns the same text for other values. Their types must be those of the current ones, because the cache is shared.
	 */
	ParsedText withValues(Value thisValue, Variables variables) {
		return new ParsedText(parseResult, code, thisValue, variables, expectation, cache);
	}

	String getText() {
		return parseResult.getText();
	}

	Node getRoot() {
		return parseResult.getRoot();
	}
}
