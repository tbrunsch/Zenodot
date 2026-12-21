package dd.kms.zenodot.tests.completionTests;

import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.common.AccessModifier;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

public class MethodSideEffectTest
{
	private EvaluationMode evaluationMode;

	private void init(EvaluationMode evaluationMode) {
		this.evaluationMode = evaluationMode;
	}

	public static Object[] getEvaluationModes() {
		return EvaluationMode.values();
	}

	@ParameterizedTest
	@MethodSource("getEvaluationModes")
	public void testMethodSideEffect(EvaluationMode evaluationMode) {
		init(evaluationMode);
		TestClass testInstance = new TestClass();
		String expression = "f(g(), s)";
		int caretPosition = expression.length();
		ParserSettings parserSettings = ParserSettingsBuilder.create()
			.minimumMethodAccessModifier(AccessModifier.PACKAGE_PRIVATE)
			.evaluationMode(evaluationMode)
			.build();
		boolean encounteredParseException = false;
		try {
			Parsers.createExpressionParser(parserSettings).getCompletions(expression, caretPosition, testInstance);
			Assertions.fail("Expected ParseException");
		} catch (ParseException ignored) {
			encounteredParseException = true;
		}
		Assertions.assertTrue(encounteredParseException, "Did not encounter a parse exception");

		if (evaluationMode == EvaluationMode.DYNAMIC_TYPING) {
			Assertions.assertEquals(testInstance.sideEffectCounter, 1, "Did not trigger side effect");
		} else {
			Assertions.assertEquals(testInstance.sideEffectCounter, 0, "Triggered side effect despite parse error");
		}
	}

	private static class TestClass
	{
		int sideEffectCounter = 0;

		double f(int i, String s) {
			return 1.0;
		}

		int g() {
			return sideEffectCounter++;
		}
	}
}
