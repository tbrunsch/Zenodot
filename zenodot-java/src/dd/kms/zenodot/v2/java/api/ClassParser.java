package dd.kms.zenodot.v2.java.api;

import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.impl.interpreter.Interpreter;

import java.util.List;

/**
 * Parser for class names, taking the imports of the settings into account
 */
public final class ClassParser
{
	private final Interpreter	interpreter;

	ClassParser(ParserSettings settings) {
		this.interpreter = new Interpreter(settings, Variables.create(), false);
	}

	public List<CodeCompletion> getCompletions(String text, int caretPosition) throws ParseException {
		return interpreter.completeName(text, caretPosition, false);
	}

	public Class<?> evaluate(String className) throws ParseException {
		return (Class<?>) interpreter.resolveName(className, false);
	}
}
