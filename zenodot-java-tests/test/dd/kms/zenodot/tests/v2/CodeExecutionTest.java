package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.CompiledExpression;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.common.AccessModifier;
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
		ExpressionParser parser = createParser(mode);
		TestClass testInstance = new TestClass();
		assertEquals(45,	parser.execute("int sum = 0; for (int i = 0; i < 10; i++) { sum += i; } return sum;", testInstance));
		assertEquals(10,	parser.execute("int i = 0; while (true) { if (i == 10) break; i++; } return i;", testInstance));
		assertEquals(25,	parser.execute("int sum = 0; for (int i = 0; i < 10; i++) { if (i % 2 == 0) continue; sum += i; } return sum;", testInstance));
		assertEquals(1,		parser.execute("int i = 5; do { i -= 2; } while (i > 1); return i;", testInstance));
		assertEquals(6,		parser.execute("int sum = 0; for (int v : values) sum += v; return sum;", testInstance));
		assertEquals("abc",	parser.execute("String s = \"\"; for (Object o : names) { s += o; } return s;", testInstance));
		assertEquals("neg",	parser.execute("int x = -3; if (x > 0) { return \"pos\"; } else if (x < 0) { return \"neg\"; } else { return \"zero\"; }", testInstance));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testExceptions(EvaluationMode mode) throws ParseException {
		ExpressionParser parser = createParser(mode);
		TestClass testInstance = new TestClass();
		assertEquals("caught x",	parser.execute("try { throw new IllegalStateException(\"x\"); } catch (IllegalStateException e) { return \"caught \" + e.getMessage(); }", testInstance));
		assertEquals(2,				parser.execute("int n = 0; try { n++; } finally { n++; } return n;", testInstance));
		assertEquals("npe",			parser.execute("try { String s = null; s.length(); return \"no\"; } catch (NullPointerException e) { return \"npe\"; }", testInstance));
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.execute("throw new UnsupportedOperationException(\"boom\");", testInstance));
		assertEquals(UnsupportedOperationException.class, e.getCause().getClass(), e.getMessage());
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testOperators(EvaluationMode mode) throws ParseException {
		ExpressionParser parser = createParser(mode);
		TestClass testInstance = new TestClass();
		assertEquals(3,			parser.evaluate("counter++", testInstance));
		assertEquals(4,			testInstance.counter);
		assertEquals(4,			parser.evaluate("counter--", testInstance));
		assertEquals(3,			testInstance.counter);
		assertEquals("odd",		parser.evaluate("counter % 2 == 0 ? \"even\" : \"odd\"", testInstance));
		assertEquals(2.5,		parser.evaluate("counter > 0 ? 2.5 : 1", testInstance));
		assertEquals((byte) 7,	parser.execute("byte b = 5; b += 2; return b;", testInstance));
		assertEquals((byte) 5,	parser.execute("byte b = 5; return b;", testInstance));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testLambdasWithBlockBodies(EvaluationMode mode) throws ParseException {
		ExpressionParser parser = createParser(mode);
		TestClass testInstance = new TestClass();
		parser.execute("names.forEach((Object o) -> { if (!o.equals(\"b\")) { log.add(o + \"!\"); } });", testInstance);
		assertEquals(2, testInstance.log.size());
		assertEquals("a!", testInstance.log.get(0));
		assertEquals("c!", testInstance.log.get(1));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testSemanticErrors(EvaluationMode mode) {
		ExpressionParser parser = createParser(mode);
		TestClass testInstance = new TestClass();
		assertThrows(SemanticException.class, () -> parser.execute("final int x = 1; x = 2; return x;", testInstance));
		assertThrows(SemanticException.class, () -> parser.execute("int x = 1; int x = 2; return x;", testInstance));
		assertThrows(SemanticException.class, () -> parser.execute("{ int y = 1; } return y;", testInstance));
		assertThrows(SemanticException.class, () -> parser.execute("String s = 5; return s;", testInstance));
		assertThrows(SemanticException.class, () -> parser.execute("break;", testInstance));
	}

	/**
	 * Under dynamic typing, the code is executed without prior analysis (as in Zenodot 1), so side effects
	 * before the error happen
	 */
	@ParameterizedTest
	@EnumSource(value = EvaluationMode.class, names = { "STATIC_TYPING", "MIXED" })
	public void testErrorsHaveNoSideEffects(EvaluationMode mode) {
		ExpressionParser parser = createParser(mode);
		TestClass testInstance = new TestClass();
		// the error comes after the side effect: no part of the code is executed
		assertThrows(SemanticException.class, () -> parser.execute("counter = 10; unknownVariable = 1;", testInstance));
		assertEquals(3, testInstance.counter);
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testCompiledCode(EvaluationMode mode) throws ParseException {
		ExpressionParser parser = createParser(mode);
		CompiledExpression compiled = parser.compileCode("int sum = 0; for (int v : values) sum += v * factor; return sum;", TestClass.class);
		TestClass instance1 = new TestClass();
		TestClass instance2 = new TestClass();
		instance2.factor = 10;
		assertEquals(6,		compiled.evaluate(instance1));
		assertEquals(60,	compiled.evaluate(instance2));
	}

	private static ExpressionParser createParser(EvaluationMode mode) {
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
	}
}
