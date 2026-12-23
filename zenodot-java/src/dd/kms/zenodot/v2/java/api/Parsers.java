package dd.kms.zenodot.v2.java.api;

import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.impl.classes.ClassDataProvider;

import java.util.Comparator;

/**
 * Entry point of Zenodot: creates parsers for expressions, code, lambdas, classes and packages
 */
public final class Parsers
{
	/**
	 * Sorts completions by their rating, best first
	 */
	public static final Comparator<CodeCompletion>	COMPLETION_COMPARATOR	= Comparator.comparing(CodeCompletion::getRating).thenComparing(CodeCompletion::getType);

	/**
	 * Builds the class index in the background. Otherwise, it is built when it is needed for the first time.
	 */
	public static void preloadClasses() {
		ClassDataProvider.preload();
	}

	public static ExpressionParser createExpressionParser(ParserSettings settings) {
		return createExpressionParserBuilder(settings).createExpressionParser();
	}

	public static CodeParser createCodeParser(ParserSettings settings) {
		return createExpressionParserBuilder(settings).createCodeParser();
	}

	public static ExpressionParserBuilder createExpressionParserBuilder(ParserSettings settings) {
		return new ExpressionParserBuilder(settings);
	}

	public static ClassParser createClassParser(ParserSettings settings) {
		return new ClassParser(settings);
	}

	public static PackageParser createPackageParser(ParserSettings settings) {
		return new PackageParser(settings);
	}

	private Parsers() {}
}
