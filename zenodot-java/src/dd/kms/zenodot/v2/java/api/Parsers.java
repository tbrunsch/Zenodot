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
	 * Scans the class path for the names of all classes and packages, and returns when this is done. That takes a second or more.
	 * Without this call, the first text that needs these names waits for the scan. If the time matters, e.g. because of a
	 * {@link dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder#timeout(java.time.Duration) timeout}, call this method
	 * before.<br>
	 * <br>
	 * It can also be called in a thread of the application. Until it returns, only what needs the names waits: completions
	 * that suggest classes or packages, qualified class names such as {@code java.io.File}, imports, and names that cannot be resolved.
	 */
	public static void preloadClasses() {
		ClassDataProvider.preload();
	}

	public static ExpressionParser createExpressionParser(ParserSettings settings) {
		return createParserBuilder(settings).createExpressionParser();
	}

	public static CodeParser createCodeParser(ParserSettings settings) {
		return createParserBuilder(settings).createCodeParser();
	}

	public static ParserBuilder createParserBuilder(ParserSettings settings) {
		return new ParserBuilder(settings);
	}

	public static ClassParser createClassParser(ParserSettings settings) {
		return new ClassParser(settings);
	}

	public static PackageParser createPackageParser(ParserSettings settings) {
		return new PackageParser(settings);
	}

	private Parsers() {}
}
