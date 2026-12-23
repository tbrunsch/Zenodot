package dd.kms.zenodot.v2.java.api;

import dd.kms.zenodot.v2.java.api.settings.ParserSettings;

/**
 * Evaluates, completes and compiles single Java expressions, e.g. {@code names.get(0).length()}. Use a
 * {@link CodeParser} for statements.
 */
public class ExpressionParser extends JavaParser
{
	ExpressionParser(ParserSettings settings, Variables variables) {
		super(settings, variables, false);
	}
}
