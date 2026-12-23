package dd.kms.zenodot.v2.java.api;

import dd.kms.zenodot.v2.java.api.settings.ParserSettings;

/**
 * Creates expression parsers, code parsers and lambda parsers that share settings and variables
 */
public final class ExpressionParserBuilder
{
	private final ParserSettings	settings;
	private Variables				variables	= Variables.create();

	ExpressionParserBuilder(ParserSettings settings) {
		this.settings = settings;
	}

	/**
	 * Sets the variables that can be used in expressions. Assignments in expressions change them.
	 */
	public ExpressionParserBuilder variables(Variables variables) {
		this.variables = variables;
		return this;
	}

	public ExpressionParser createExpressionParser() {
		return new ExpressionParser(settings, variables);
	}

	public CodeParser createCodeParser() {
		return new CodeParser(settings, variables);
	}

	/**
	 * Creates a parser for lambdas that implement {@code functionalInterface}
	 */
	public <T> LambdaExpressionParser<T> createLambdaParser(Class<T> functionalInterface) {
		return new LambdaExpressionParser<>(settings, variables, functionalInterface, null);
	}

	/**
	 * Creates a parser for lambdas that implement {@code functionalInterface}. The parameter types replace the
	 * declared parameter types of the functional interface's method, e.g. to declare that a {@code Predicate}
	 * receives strings. They must be assignable to the declared types.
	 */
	public <T> LambdaExpressionParser<T> createLambdaParser(Class<T> functionalInterface, Class<?>... parameterTypes) {
		return new LambdaExpressionParser<>(settings, variables, functionalInterface, parameterTypes.length == 0 ? null : parameterTypes);
	}
}
