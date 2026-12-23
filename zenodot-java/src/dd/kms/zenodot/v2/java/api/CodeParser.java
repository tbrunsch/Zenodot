package dd.kms.zenodot.v2.java.api;

import dd.kms.zenodot.v2.java.api.settings.ParserSettings;

/**
 * Evaluates, completes and compiles Java code: imports, methods and statements. The result of an evaluation is the
 * value of the {@code return} statement that ends it, or {@code null}. Use an {@link ExpressionParser} for single
 * expressions.<br>
 * <br>
 * Code always has static typing, like in Java: the {@link dd.kms.zenodot.v2.java.api.settings.EvaluationMode} of the
 * settings only applies to expressions. So a text is completely checked before it is executed, and code completion does
 * not execute anything. Members of the runtime class need a cast: {@code ((String) o).length()} for an {@code Object o}.
 */
public final class CodeParser extends JavaParser
{
	CodeParser(ParserSettings settings, Variables variables) {
		super(settings, variables, true);
	}
}
