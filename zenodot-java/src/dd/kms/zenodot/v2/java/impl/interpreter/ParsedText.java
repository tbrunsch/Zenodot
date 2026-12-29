package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parser.ParseResult;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.eval.Expectation;
import dd.kms.zenodot.v2.java.api.eval.Value;

import java.util.LinkedHashSet;
import java.util.Set;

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
	 * The variables the text knows: those that existed when it was parsed. If a variable is created later, then the text must keep
	 * its meaning, even if it contains a name like that.
	 */
	final Set<String>		variableNames;

	/**
	 * What the user of the parser expects as result
	 */
	final Expectation		expectation;
	final ResolutionCache	cache;

	ParsedText(ParseResult parseResult, boolean code, Value thisValue, Variables variables, Expectation expectation) {
		this(parseResult, code, thisValue, variables, new LinkedHashSet<>(variables.getNames()), expectation, new ResolutionCache());
	}

	private ParsedText(ParseResult parseResult, boolean code, Value thisValue, Variables variables, Set<String> variableNames, Expectation expectation, ResolutionCache cache) {
		this.parseResult = parseResult;
		this.code = code;
		this.thisValue = thisValue;
		this.variables = variables;
		this.variableNames = variableNames;
		this.expectation = expectation;
		this.cache = cache;
	}

	/**
	 * Returns the same text for other values. Their types must be those of the current ones, because the cache is shared.
	 */
	ParsedText withValues(Value thisValue, Variables variables) {
		return new ParsedText(parseResult, code, thisValue, variables, variableNames, expectation, cache);
	}

	String getText() {
		return parseResult.getText();
	}

	Node getRoot() {
		return parseResult.getRoot();
	}
}
