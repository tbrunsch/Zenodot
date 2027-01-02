package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.CompiledExpression;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParserBuilder;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.common.AccessModifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Statements and operators that Zenodot 1 did not support
 */
public class CodeExecutionTest
{
	@Test
	public void testControlFlow() throws ParseException {
		CodeParser parser = createParser();
		TestClass testInstance = new TestClass();
		assertEquals(45,	parser.evaluate("int sum = 0; for (int i = 0; i < 10; i++) { sum += i; } return sum;", testInstance));
		assertEquals(10,	parser.evaluate("int i = 0; while (true) { if (i == 10) break; i++; } return i;", testInstance));
		assertEquals(25,	parser.evaluate("int sum = 0; for (int i = 0; i < 10; i++) { if (i % 2 == 0) continue; sum += i; } return sum;", testInstance));
		assertEquals(1,		parser.evaluate("int i = 5; do { i -= 2; } while (i > 1); return i;", testInstance));
		assertEquals(6,		parser.evaluate("int sum = 0; for (int v : values) sum += v; return sum;", testInstance));
		assertEquals("abc",	parser.evaluate("String s = \"\"; for (Object o : names) { s += o; } return s;", testInstance));
		assertEquals("neg",	parser.evaluate("int x = -3; if (x > 0) { return \"pos\"; } else if (x < 0) { return \"neg\"; } else { return \"zero\"; }", testInstance));
	}

	@Test
	public void testExceptions() throws ParseException {
		CodeParser parser = createParser();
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
		CodeParser parser = createParser();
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

	@Test
	public void testLambdasWithBlockBodies() throws ParseException {
		CodeParser parser = createParser();
		TestClass testInstance = new TestClass();
		parser.evaluate("names.forEach((Object o) -> { if (!o.equals(\"b\")) { log.add(o + \"!\"); } });", testInstance);
		assertEquals(2, testInstance.log.size());
		assertEquals("a!", testInstance.log.get(0));
		assertEquals("c!", testInstance.log.get(1));
	}

	/**
	 * Failures that Java only detects at runtime can be caught by the script
	 */
	@Test
	public void testRuntimeFailuresCanBeCaught() throws ParseException {
		CodeParser parser = createParser();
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
	 * Code has static typing, whatever the settings say. Expressions have the mode of the settings.
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testStaticTypingForCode(EvaluationMode mode) throws ParseException {
		TestClass testInstance = new TestClass();
		ParserBuilder builder = Parsers.createParserBuilder(createSettings(mode));
		ExpressionParser expressionParser = builder.createExpressionParser();
		if (mode == EvaluationMode.STATIC_TYPING) {
			assertThrows(SemanticException.class, () -> expressionParser.evaluate("object.length()", testInstance));
		} else {
			assertEquals(4, expressionParser.evaluate("object.length()", testInstance));
		}

		CodeParser parser = builder.createCodeParser();
		// evaluation, compilation, completion and report use the declared type; the error prevents the side effect
		String code = "counter = 10; return object.length();";
		assertThrows(SemanticException.class, () -> parser.evaluate(code, testInstance));
		assertThrows(SemanticException.class, () -> parser.compile(code, testInstance));
		assertEquals(1, parser.getConstructs(code, testInstance).getErrors().size());
		String codeToComplete = "counter = 10; object.leng";
		assertTrue(parser.getCompletions(codeToComplete, codeToComplete.length(), testInstance).stream().noneMatch(completion -> completion.getTextToInsert().equals("length()")));
		assertEquals(3, testInstance.counter);
		assertEquals(4, parser.evaluate("return ((String) object).length();", testInstance));
		// the overload is selected by the declared type, like in Java
		assertEquals(true, parser.evaluate("Object o = new char[]{ 'a' }; return String.valueOf(o).startsWith(\"[C@\");", testInstance));
	}

	/**
	 * Without an object for {@code this}, only static members can be used. Others fail like those of any other object that is {@code null}.
	 */
	@Test
	public void testUnqualifiedMembersWithoutThis() throws ParseException {
		CodeParser parser = createParser();
		for (String code : new String[]{ "return toString();", "return this.toString();", "return counter;", "return this.counter;" }) {
			CompiledExpression compiled = parser.compileForType(code, TestClass.class);
			EvaluationException e = assertThrows(EvaluationException.class, () -> compiled.evaluate(null), code);
			assertInstanceOf(NullPointerException.class, e.getCause(), code);
		}
		assertEquals(2, parser.compileForType("return max(1, 2);", Math.class).evaluate(null));
		assertEquals(Math.PI, parser.compileForType("return PI;", Math.class).evaluate(null));
		assertThrows(SemanticException.class, () -> parser.evaluate("return unknown();", null));
	}

	@Test
	public void testSemanticErrors() {
		CodeParser parser = createParser();
		TestClass testInstance = new TestClass();
		assertThrows(SemanticException.class, () -> parser.evaluate("final int x = 1; x = 2; return x;", testInstance));
		assertThrows(SemanticException.class, () -> parser.evaluate("int x = 1; int x = 2; return x;", testInstance));
		assertThrows(SemanticException.class, () -> parser.evaluate("{ int y = 1; } return y;", testInstance));
		assertThrows(SemanticException.class, () -> parser.evaluate("String s = 5; return s;", testInstance));
		assertThrows(SemanticException.class, () -> parser.evaluate("break;", testInstance));
	}

	@Test
	public void testErrorsHaveNoSideEffects() {
		CodeParser parser = createParser();
		TestClass testInstance = new TestClass();
		// the error comes after the side effect: no part of the code is executed
		assertThrows(SemanticException.class, () -> parser.evaluate("counter = 10; unknownVariable = 1;", testInstance));
		assertEquals(3, testInstance.counter);
	}

	@Test
	public void testCompiledCode() throws ParseException {
		CodeParser parser = createParser();
		CompiledExpression compiled = parser.compileForType("int sum = 0; for (int v : values) sum += v * factor; return sum;", TestClass.class);
		TestClass instance1 = new TestClass();
		TestClass instance2 = new TestClass();
		instance2.factor = 10;
		assertEquals(6,		compiled.evaluate(instance1));
		assertEquals(60,	compiled.evaluate(instance2));
	}

	private static CodeParser createParser() {
		return Parsers.createCodeParser(createSettings(EvaluationMode.STATIC_TYPING));
	}

	private static ExpressionParser createExpressionParser(EvaluationMode mode) {
		return Parsers.createExpressionParser(createSettings(mode));
	}

	private static ParserSettings createSettings(EvaluationMode mode) {
		return ParserSettingsBuilder.create()
			.evaluationMode(mode)
			.minimumFieldAccessModifier(AccessModifier.PACKAGE_PRIVATE)
			.minimumMethodAccessModifier(AccessModifier.PACKAGE_PRIVATE)
			.build();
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
