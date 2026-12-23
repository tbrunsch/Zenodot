package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.CompiledExpression;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.common.AccessModifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Statements and operators that Zenodot 1 did not support
 */
public class CodeExecutionTest
{
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testControlFlow(EvaluationMode mode) throws ParseException {
		CodeParser parser = createParser(mode);
		TestClass testInstance = new TestClass();
		assertEquals(45,	parser.evaluate("int sum = 0; for (int i = 0; i < 10; i++) { sum += i; } return sum;", testInstance));
		assertEquals(10,	parser.evaluate("int i = 0; while (true) { if (i == 10) break; i++; } return i;", testInstance));
		assertEquals(25,	parser.evaluate("int sum = 0; for (int i = 0; i < 10; i++) { if (i % 2 == 0) continue; sum += i; } return sum;", testInstance));
		assertEquals(1,		parser.evaluate("int i = 5; do { i -= 2; } while (i > 1); return i;", testInstance));
		assertEquals(6,		parser.evaluate("int sum = 0; for (int v : values) sum += v; return sum;", testInstance));
		assertEquals("abc",	parser.evaluate("String s = \"\"; for (Object o : names) { s += o; } return s;", testInstance));
		assertEquals("neg",	parser.evaluate("int x = -3; if (x > 0) { return \"pos\"; } else if (x < 0) { return \"neg\"; } else { return \"zero\"; }", testInstance));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testExceptions(EvaluationMode mode) throws ParseException {
		CodeParser parser = createParser(mode);
		TestClass testInstance = new TestClass();
		assertEquals("caught x",	parser.evaluate("try { throw new IllegalStateException(\"x\"); } catch (IllegalStateException e) { return \"caught \" + e.getMessage(); }", testInstance));
		assertEquals(2,				parser.evaluate("int n = 0; try { n++; } finally { n++; } return n;", testInstance));
		assertEquals("npe",			parser.evaluate("try { String s = null; s.length(); return \"no\"; } catch (NullPointerException e) { return \"npe\"; }", testInstance));
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate("throw new UnsupportedOperationException(\"boom\");", testInstance));
		assertEquals(UnsupportedOperationException.class, e.getCause().getClass(), e.getMessage());
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testOperators(EvaluationMode mode) throws ParseException {
		CodeParser parser = createParser(mode);
		ExpressionParser expressionParser = createExpressionParser(mode);
		TestClass testInstance = new TestClass();
		assertEquals(3,			expressionParser.evaluate("counter++", testInstance));
		assertEquals(4,			testInstance.counter);
		assertEquals(4,			expressionParser.evaluate("counter--", testInstance));
		assertEquals(3,			testInstance.counter);
		assertEquals("odd",		expressionParser.evaluate("counter % 2 == 0 ? \"even\" : \"odd\"", testInstance));
		assertEquals(2.5,		expressionParser.evaluate("counter > 0 ? 2.5 : 1", testInstance));
		assertEquals((byte) 7,	parser.evaluate("byte b = 5; b += 2; return b;", testInstance));
		assertEquals((byte) 5,	parser.evaluate("byte b = 5; return b;", testInstance));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testLambdasWithBlockBodies(EvaluationMode mode) throws ParseException {
		CodeParser parser = createParser(mode);
		TestClass testInstance = new TestClass();
		parser.evaluate("names.forEach((Object o) -> { if (!o.equals(\"b\")) { log.add(o + \"!\"); } });", testInstance);
		assertEquals(2, testInstance.log.size());
		assertEquals("a!", testInstance.log.get(0));
		assertEquals("c!", testInstance.log.get(1));
	}

	/**
	 * Failures that Java only detects at runtime can be caught by the script in every mode
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testRuntimeFailuresCanBeCaught(EvaluationMode mode) throws ParseException {
		CodeParser parser = createParser(mode);
		String[][] failures = {
			{ "Integer i = (Integer) getText();",							"ClassCastException" },
			{ "Object o = \"a\"; Integer i = (Integer) o;",				"ClassCastException" },
			{ "java.util.List raw = names; Integer i = raw.get(0);",		"ClassCastException" },
			{ "int i = getNull();",											"NullPointerException" },
			{ "int i = (int) getNull();",									"NullPointerException" },
			{ "Math.abs(getNull());",										"NullPointerException" },
			{ "for (int i : java.util.Arrays.asList(getNull(), 1)) { }",	"NullPointerException" },
			{ "int[] a = new int[1]; int i = a[5];",						"ArrayIndexOutOfBoundsException" },
			{ "int[] a = new int[-1];",										"NegativeArraySizeException" },
			{ "long[] a = new long[Integer.MAX_VALUE];",					"OutOfMemoryError" }
		};
		for (String[] failure : failures) {
			String code = "try { " + failure[0] + " return \"no failure\"; } catch (Throwable t) { return t.getClass().getSimpleName(); }";
			assertEquals(failure[1], parser.evaluate(code, new TestClass()), failure[0]);
			EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate(failure[0], new TestClass()), failure[0]);
			assertEquals(failure[1], e.getCause().getClass().getSimpleName(), failure[0]);
		}
	}

	/**
	 * Code has static typing instead of mixed typing, expressions keep it
	 */
	@Test
	public void testNoMixedTypingForCode() throws ParseException {
		assertEquals(4, createExpressionParser(EvaluationMode.MIXED).evaluate("object.length()", new TestClass()));
		assertEquals(4, createParser(EvaluationMode.DYNAMIC_TYPING).evaluate("return object.length();", new TestClass()));
		for (EvaluationMode mode : new EvaluationMode[]{ EvaluationMode.STATIC_TYPING, EvaluationMode.MIXED }) {
			CodeParser parser = createParser(mode);
			assertThrows(SemanticException.class, () -> parser.evaluate("return object.length();", new TestClass()));
			// the overload is selected by the declared type, like in Java
			assertEquals(true, parser.evaluate("Object o = new char[]{ 'a' }; return String.valueOf(o).startsWith(\"[C@\");", new TestClass()));
		}
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testSemanticErrors(EvaluationMode mode) {
		CodeParser parser = createParser(mode);
		TestClass testInstance = new TestClass();
		assertThrows(SemanticException.class, () -> parser.evaluate("final int x = 1; x = 2; return x;", testInstance));
		assertThrows(SemanticException.class, () -> parser.evaluate("int x = 1; int x = 2; return x;", testInstance));
		assertThrows(SemanticException.class, () -> parser.evaluate("{ int y = 1; } return y;", testInstance));
		assertThrows(SemanticException.class, () -> parser.evaluate("String s = 5; return s;", testInstance));
		assertThrows(SemanticException.class, () -> parser.evaluate("break;", testInstance));
	}

	/**
	 * Under dynamic typing, the code is executed without prior analysis (as in Zenodot 1), so side effects
	 * before the error happen
	 */
	@ParameterizedTest
	@EnumSource(value = EvaluationMode.class, names = { "STATIC_TYPING", "MIXED" })
	public void testErrorsHaveNoSideEffects(EvaluationMode mode) {
		CodeParser parser = createParser(mode);
		TestClass testInstance = new TestClass();
		// the error comes after the side effect: no part of the code is executed
		assertThrows(SemanticException.class, () -> parser.evaluate("counter = 10; unknownVariable = 1;", testInstance));
		assertEquals(3, testInstance.counter);
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testCompiledCode(EvaluationMode mode) throws ParseException {
		CodeParser parser = createParser(mode);
		CompiledExpression compiled = parser.compileForType("int sum = 0; for (int v : values) sum += v * factor; return sum;", TestClass.class);
		TestClass instance1 = new TestClass();
		TestClass instance2 = new TestClass();
		instance2.factor = 10;
		assertEquals(6,		compiled.evaluate(instance1));
		assertEquals(60,	compiled.evaluate(instance2));
	}

	private static CodeParser createParser(EvaluationMode mode) {
		return Parsers.createCodeParser(ParserSettingsBuilder.create()
			.evaluationMode(mode)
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
		int				counter	= 3;
		int				factor	= 1;
		int[]			values	= { 1, 2, 3 };
		List<String>	names	= java.util.Arrays.asList("a", "b", "c");
		List<Object>	log		= new ArrayList<>();
		Object			object	= "text";

		Object getText() {
			return "text";
		}

		Integer getNull() {
			return null;
		}
	}
}
