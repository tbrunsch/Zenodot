package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.common.AccessModifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Arrays;
import java.util.List;
import java.util.function.IntBinaryOperator;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Local variable type inference with {@code var}. See the concept, section "var".
 */
public class VarTest
{
	@Test
	public void testLocalVariables() throws ParseException {
		CodeParser parser = createParser();
		TestClass testInstance = new TestClass();
		assertEquals(3,		parser.evaluate("var i = 1; i += 2; return i;", testInstance));
		assertEquals(2,		parser.evaluate("var s = \"ab\"; return s.length();", testInstance));
		assertEquals(5,		parser.evaluate("final var x = 5; return x;", testInstance));
		// the type is the declared type of the initializer: getObject() is declared to return an Object
		assertEquals(5,		parser.evaluate("var o = getObject(); o = 5; return o;", testInstance));
		// primitive types are kept
		assertError("var i = 1; i = 2.5;");
		assertError("var b = (byte) 1; b = 300;");
		assertError("final var x = 5; x = 6;");
	}

	@Test
	public void testDeclaredTypeOfInitializer() throws ParseException {
		CodeParser parser = createParser();
		TestClass testInstance = new TestClass();
		ExpressionParser expressionParser = createExpressionParser(EvaluationMode.DYNAMIC_TYPING);
		/*
		 * The variable has the declared type Object, like a variable declared as Object. Only dynamic typing, which
		 * expressions can have, uses the runtime type String for the call.
		 */
		for (String type : Arrays.asList("var", "Object")) {
			String declaration = type + " o = getObject(); ";
			assertThrows(SemanticException.class, () -> parser.evaluate(declaration + "return o.length();", testInstance));
			assertEquals(1, expressionParser.evaluate("switch (1) { default -> { " + declaration + "yield o.length(); } }", testInstance));
		}
	}

	@Test
	public void testLoops() throws ParseException {
		CodeParser parser = createParser();
		TestClass testInstance = new TestClass();
		assertEquals(3,			parser.evaluate("int sum = 0; for (var i = 0; i < 3; i++) { sum += i; } return sum;", testInstance));
		assertEquals(6,			parser.evaluate("int sum = 0; for (var n : numbers) { sum += n; } return sum;", testInstance));
		assertEquals("abbccc",	parser.evaluate("String result = \"\"; for (final var name : names) { result += name; } return result;", testInstance));
		// over an array, the variable has the component type
		assertError("for (var n : numbers) { n = 2.5; }");
		// over an Iterable, the variable has the type Object, because generics are not tracked
		assertEquals(7,			parser.evaluate("for (var o : objects) { o = 7; return o; } return 0;", testInstance));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testLambdaParameters(EvaluationMode mode) throws ParseException {
		ExpressionParser parser = createExpressionParser(mode);
		TestClass testInstance = new TestClass();
		assertEquals(5,		parser.evaluate("combine((var a, var b) -> a + b)", testInstance));
		assertEquals(6,		parser.evaluate("combine((final var a, final var b) -> a * b)", testInstance));
		assertError("combine((var a, int b) -> a + b)",	"'var' must be used for all lambda parameters or for none");
		assertError("combine((int a, var b) -> a + b)",	"'var' must be used for all lambda parameters or for none");
		assertError("combine((var a, b) -> a + b)",		"'var' must be used for all lambda parameters or for none");
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testVarAsName(EvaluationMode mode) throws ParseException {
		CodeParser parser = createParser();
		ExpressionParser expressionParser = createExpressionParser(mode);
		TestClass testInstance = new TestClass();
		assertEquals(2,		parser.evaluate("int var = 1; return var + 1;", testInstance));
		assertEquals(3,		parser.evaluate("var var = 3; return var;", testInstance));
		assertEquals(2,		parser.evaluate("String var = \"ab\"; return var.length();", testInstance));
		assertEquals(8,		expressionParser.evaluate("combine((var, b) -> var * b) + 2", testInstance));
	}

	@Test
	public void testErrors() {
		assertError("var x;",									"Cannot infer the type of 'var' without an initializer");
		assertError("var x = null;",							"Cannot infer the type of 'var' from null");
		assertError("var x = (null);",						"Cannot infer the type of 'var' from null");
		assertError("var f = s -> s;",						"Cannot infer the type of 'var' from a lambda");
		assertError("var f = (String::length);",				"Cannot infer the type of 'var' from a method reference");
		assertError("var a = {1, 2};",						"Cannot infer the type of 'var' from an array initializer");
		assertError("var a = 1, b = 2;",						"'var' is not allowed in a declaration of several variables");
		assertError("var a[] = new int[1];",					"'var' is not allowed with array brackets");
		assertError("var[] a = new int[1];",					"'var' is not allowed with array brackets");
		assertError("var<String> a = \"\";",					"'var' is not allowed with type arguments");
		assertError("for (var i = 0, j = 0; i < 1; i++) {}",	"'var' is not allowed in a declaration of several variables");
		assertError("for (var[] a : matrix) {}",				"'var' is not allowed with array brackets");
	}

	@Test
	public void testErrorPosition() {
		String code = "int a = 1; var b;";
		ParseException e = assertThrows(ParseException.class, () -> createParser().evaluate(code, new TestClass()));
		assertEquals(code.indexOf("b;"), e.getPosition());
	}

	@Test
	public void testCompletion() throws ParseException {
		assertEquals("length()",	getFirstCompletion("var text = \"abc\"; text.len"));
		assertEquals("getObject()",	getFirstCompletion("var o = getObj"));
		assertEquals("length",		getFirstCompletion("for (var n : numbers) { numbers.len"));
	}

	private static void assertError(String code) {
		assertThrows(ParseException.class, () -> createParser().evaluate(code, new TestClass()));
	}

	private static void assertError(String code, String expectedMessage) {
		ParseException e = assertThrows(ParseException.class, () -> createParser().evaluate(code, new TestClass()));
		assertTrue(e.getMessage().contains(expectedMessage), e.getMessage());
	}

	private static String getFirstCompletion(String code) throws ParseException {
		List<CodeCompletion> completions = createParser().getCompletions(code, code.length(), new TestClass());
		List<String> texts = completions.stream()
			.sorted(Parsers.COMPLETION_COMPARATOR)
			.map(CodeCompletion::getTextToInsert)
			.collect(Collectors.toList());
		return texts.isEmpty() ? null : texts.get(0);
	}

	private static CodeParser createParser() {
		return Parsers.createCodeParser(ParserSettingsBuilder.create()
			.minimumFieldAccessModifier(AccessModifier.PACKAGE_PRIVATE)
			.minimumMethodAccessModifier(AccessModifier.PACKAGE_PRIVATE)
			.build());
	}

	private static ExpressionParser createExpressionParser(EvaluationMode mode) {
		return Parsers.createExpressionParser(ParserSettingsBuilder.create()
			.evaluationMode(mode)
			.minimumFieldAccessModifier(AccessModifier.PACKAGE_PRIVATE)
			.minimumMethodAccessModifier(AccessModifier.PACKAGE_PRIVATE)
			.build());
	}

	static class TestClass
	{
		final List<String>	names	= Arrays.asList("a", "bb", "ccc");
		final List<Object>	objects	= Arrays.asList("x");
		final int[]			numbers	= { 1, 2, 3 };
		final int[][]		matrix	= { { 1 } };

		Object getObject() {
			return "a";
		}

		int combine(IntBinaryOperator operator) {
			return operator.applyAsInt(2, 3);
		}
	}
}
