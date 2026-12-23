package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.common.AccessModifier;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Completions in code, which Zenodot 1 did not support
 */
public class CodeCompletionTest
{
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testLocalVariables(EvaluationMode mode) throws ParseException {
		assertEquals("myCounter",	getFirstCompletion(mode, "int myCounter = 0; myC"));
		assertEquals("length()",	getFirstCompletion(mode, "String text = \"abc\"; text.len"));
		assertEquals("inner",		getFirstCompletion(mode, "for (int inner = 0; inner < 3; inner++) { inn"));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testVarArgsMethod(EvaluationMode mode) throws ParseException {
		List<String> completions = getCompletions(mode, "String.form", new TestClass());
		assertTrue(completions.contains("format(String, Object...)"), completions.toString());
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testBodiesThatHaveNotRun(EvaluationMode mode) throws ParseException {
		// the loop body and the lambda body have not run when the completion is requested
		assertEquals("length()",	getFirstCompletion(mode, "for (String s : names) { s.len"));
		assertEquals("length()",	getFirstCompletion(mode, "names.forEach((String s) -> s.len"));
		assertEquals("isEmpty()",	getFirstCompletion(mode, "while (counter < 0) { names.isEm"));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testCompletionHasNoSideEffects(EvaluationMode mode) throws ParseException {
		TestClass testInstance = new TestClass();
		getCompletions(mode, "counter++; counter = 5; names.isEm", testInstance);
		if (mode != EvaluationMode.DYNAMIC_TYPING) {
			assertEquals(3, testInstance.counter);
		}
	}

	private static String getFirstCompletion(EvaluationMode mode, String code) throws ParseException {
		List<String> completions = getCompletions(mode, code, new TestClass());
		return completions.isEmpty() ? null : completions.get(0);
	}

	private static List<String> getCompletions(EvaluationMode mode, String code, TestClass testInstance) throws ParseException {
		ExpressionParser parser = Parsers.createExpressionParser(ParserSettingsBuilder.create()
			.evaluationMode(mode)
			.minimumFieldAccessModifier(AccessModifier.PACKAGE_PRIVATE)
			.build());
		List<CodeCompletion> completions = parser.getCodeCompletions(code, code.length(), testInstance);
		return completions.stream()
			.sorted(Parsers.COMPLETION_COMPARATOR)
			.map(CodeCompletion::toString)
			.collect(Collectors.toList());
	}

	static class TestClass
	{
		int				counter	= 3;
		List<String>	names	= java.util.Arrays.asList("a", "b", "c");
	}
}
