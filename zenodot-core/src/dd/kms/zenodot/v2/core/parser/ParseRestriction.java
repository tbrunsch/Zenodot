package dd.kms.zenodot.v2.core.parser;

/**
 * A construct that is not allowed in a certain place, although the grammar allows it elsewhere. A grammar defines its
 * restrictions as constants. A parselet imposes one with {@link Parser#parseExpression(ParseRestriction)}, and the
 * parselets of the restricted construct ask {@link Parser#isRestricted(ParseRestriction)}.<br>
 * <br>
 * Example: Java parses the label of a {@code case} without lambdas. In {@code case 1 + B -> 2;}, the name {@code B}
 * followed by {@code ->} would otherwise start the lambda {@code B -> 2}. javac uses its parser mode {@code NOLAMBDA}
 * for this.<br>
 * <br>
 * A restriction holds for the expression and its operands, i.e. for everything parsed with
 * {@link Parser#parseExpression(int)}. It is lifted for nested expressions, which parselets parse with
 * {@link Parser#parseExpression()} (e.g. in parentheses, in arguments and in lambda bodies), and for statements. So
 * {@code case 1 + B ->} is restricted, but {@code case f(x -> x) ->} contains a lambda.
 */
public final class ParseRestriction
{
	private final String	name;

	/**
	 * {@code name} is only used for debugging
	 */
	public ParseRestriction(String name) {
		this.name = name;
	}

	@Override
	public String toString() {
		return name;
	}
}
