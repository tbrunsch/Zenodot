package dd.kms.zenodot.v2.java.api;

import dd.kms.zenodot.v2.java.api.settings.ParserSettings;

/**
 * Evaluates, completes and compiles Java code: imports, methods and statements. The result of an evaluation is the
 * value of the {@code return} statement that ends it, or {@code null}. Use an {@link ExpressionParser} for single
 * expressions.<br>
 * <br>
 * Code is typed statically, like in Java, unless the settings select
 * {@link dd.kms.zenodot.v2.java.api.settings.EvaluationMode#DYNAMIC_TYPING DYNAMIC_TYPING}:
 * {@link dd.kms.zenodot.v2.java.api.settings.EvaluationMode#MIXED MIXED} typing only exists for expressions.
 */
public final class CodeParser extends JavaParser
{
	CodeParser(ParserSettings settings, Variables variables) {
		super(settings, variables, true);
	}
}
