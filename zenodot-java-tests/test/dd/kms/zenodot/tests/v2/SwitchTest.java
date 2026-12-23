package dd.kms.zenodot.tests.v2;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.common.AccessModifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Switch statements, switch expressions and {@code yield}. See the concept, section "switch". The expected values
 * are those of Java.
 */
public class SwitchTest
{
	@Test
	public void testClassicStatement() throws ParseException {
		CodeParser parser = createParser();
		TestClass testInstance = new TestClass();
		String code = "String s = \"\"; switch (k) { case 1: s += \"a\"; case 2: s += \"b\"; break; case 3: s += \"c\"; default: s += \"d\"; } return s;";
		assertEquals("ab",	parser.evaluate("int k = 1; " + code, testInstance));
		assertEquals("b",	parser.evaluate("int k = 2; " + code, testInstance));
		assertEquals("cd",	parser.evaluate("int k = 3; " + code, testInstance));
		assertEquals("d",	parser.evaluate("int k = 4; " + code, testInstance));
		// several labels per case, default in the middle, no match without default
		assertEquals(2,		parser.evaluate("int r = 0; switch (5) { case 1, 5: r = 2; break; default: r = 3; case 7: r += 1; } return r;", testInstance));
		assertEquals(4,		parser.evaluate("int r = 0; switch (6) { case 1, 5: r = 2; break; default: r = 3; case 7: r += 1; } return r;", testInstance));
		assertEquals(0,		parser.evaluate("int r = 0; switch (6) { case 1: r = 2; } return r;", testInstance));
		assertEquals(0,		parser.evaluate("int r = 0; switch (6) { } return r;", testInstance));
	}

	@Test
	public void testArrowStatement() throws ParseException {
		CodeParser parser = createParser();
		TestClass testInstance = new TestClass();
		String code = "String s = \"\"; switch (k) { case 1 -> s += \"a\"; case 2, 3 -> { s += \"b\"; } default -> s += \"d\"; } return s;";
		assertEquals("a",	parser.evaluate("int k = 1; " + code, testInstance));
		assertEquals("b",	parser.evaluate("int k = 3; " + code, testInstance));
		assertEquals("d",	parser.evaluate("int k = 4; " + code, testInstance));
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate("switch (1) { case 1 -> throw new IllegalStateException(\"x\"); }", testInstance));
		assertInstanceOf(IllegalStateException.class, e.getCause());
	}

	@Test
	public void testSelectorTypes() throws ParseException {
		CodeParser parser = createParser();
		TestClass testInstance = new TestClass();
		assertEquals(2,	parser.evaluate("switch (\"b\") { case \"a\": return 1; case \"b\": return 2; } return 0;", testInstance));
		assertEquals(2,	parser.evaluate("switch ('b') { case 'a': return 1; case 98: return 2; } return 0;", testInstance));
		assertEquals(2,	parser.evaluate("byte b = 2; switch (b) { case 1: return 1; case 2: return 2; } return 0;", testInstance));
		assertEquals(2,	parser.evaluate("Integer i = 2; switch (i) { case 1: return 1; case 2: return 2; } return 0;", testInstance));
		assertEquals(2,	parser.evaluate("switch (color) { case RED: return 1; case GREEN: return 2; } return 0;", testInstance));
		// qualified enum constants are allowed since Java 21
		assertEquals(2,	parser.evaluate("switch (color) { case Color.RED -> { return 1; } case TestClass.Color.GREEN -> { return 2; } default -> {} } return 0;", testInstance));
		// the runtime class of a constant with a body is a subclass of the enum
		assertEquals(3,	parser.evaluate("switch (blue) { case BLUE: return 3; } return 0;", testInstance));
		assertError("switch (1L) { default: }",			"Cannot switch on a value of type 'long'");
		assertError("switch (true) { default: }",			"Cannot switch on a value of type 'boolean'");
		assertError("switch (1) { case 1L: }",			"A case label of type 'long' does not match the selector type 'int'");
		assertError("byte b = 1; switch (b) { case 200: }",	"A case label of type 'int' does not match the selector type 'byte'");
		assertError("switch (\"a\") { case 1: }",			"A case label of type 'int' does not match the selector type 'java.lang.String'");
		assertError("switch (\"a\") { case null: }",		"'case null' is not supported");
		assertError("switch (color) { case YELLOW: }",	"'YELLOW' is not a constant of");
		assertError("switch (color) { case 1: }",			"A case label of an enum switch must be a constant of");
	}

	@Test
	public void testNullSelector() {
		CodeParser parser = createParser();
		TestClass testInstance = new TestClass();
		for (String selector : new String[]{ "nullString", "nullColor", "nullInteger" }) {
			EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate("switch (" + selector + ") { default: }", testInstance));
			assertInstanceOf(NullPointerException.class, e.getCause());
		}
	}

	/**
	 * Labels need not be constant expressions (see the concept), but in valid Java they are
	 */
	@Test
	public void testConstantLabels() throws ParseException {
		CodeParser parser = createParser();
		TestClass testInstance = new TestClass();
		assertEquals(2,	parser.evaluate("switch (6) { case TestClass.FIVE: return 1; case TestClass.FIVE + 1: return 2; } return 0;", testInstance));
		assertEquals(2,	parser.evaluate("final int A = 6; switch (6) { case 5: return 1; case A: return 2; } return 0;", testInstance));
		// a name before "->" is no lambda parameter, also at the end of an operand (values checked with javac)
		assertEquals(2,		parser.evaluate("final int A = 6; switch (6) { case (5) -> { return 1; } case A -> { return 2; } default -> {} } return 0;", testInstance));
		assertEquals(2,		parser.evaluate("final int A = 5; switch (6) { case (A + 1) -> { return 2; } default -> {} } return 0;", testInstance));
		assertEquals(10,	parser.evaluate("final int B = 2; return switch (3) { case 1 + B -> 10; default -> 0; };", testInstance));
		assertEquals(20,	parser.evaluate("final int B = 2; final boolean T = true; return switch (3) { case T ? 3 : B -> 20; default -> 0; };", testInstance));
		assertEquals(30,	parser.evaluate("final int B = 3; return switch (3) { case (int) B -> 30; default -> 0; };", testInstance));
		// lambdas are allowed again in nested expressions (no valid Java, because the label is no constant)
		assertEquals(40,	parser.evaluate("return switch (6) { case ((Supplier<Integer>) () -> 6).get() -> 40; default -> 0; };", testInstance));
		assertError("switch (1) { case 1: case 1: }",				"Duplicate case label");
		assertError("switch (color) { case RED, RED -> {} }",		"Duplicate case label");
		assertError("switch (1) { default: default: }",			"Duplicate default label");
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testSwitchExpression(EvaluationMode mode) throws ParseException {
		CodeParser parser = createParser();
		ExpressionParser expressionParser = createExpressionParser(mode);
		TestClass testInstance = new TestClass();
		assertEquals("two",	expressionParser.evaluate("switch (2) { case 1 -> \"one\"; case 2 -> \"two\"; default -> \"many\"; }", testInstance));
		assertEquals(4,		parser.evaluate("int k = 2; int x = switch (k) { case 1 -> 1; default -> { int y = k * 2; yield y; } }; return x;", testInstance));
		assertEquals(3,		parser.evaluate("int x = switch (2) { case 1: yield 1; case 2: System.out.print(\"\"); default: yield 3; }; return x;", testInstance));
		assertEquals(2,		parser.evaluate("return switch (color) { case RED -> 1; case GREEN -> 2; case BLUE -> 3; };", testInstance));
		assertEquals(6,		expressionParser.evaluate("switch (1) { default -> 2; } * 3", testInstance));
		// yield in a loop and in a switch statement within the switch expression
		assertEquals(3,		parser.evaluate("return switch (1) { default -> { for (int i = 0; ; i++) { if (i == 3) yield i; } } };", testInstance));
		assertEquals(5,		parser.evaluate("return switch (1) { default -> { switch (2) { case 2: yield 5; } yield 0; } };", testInstance));
		// a lambda as result gets the functional interface of the target
		assertEquals("x",	parser.evaluate("Supplier<String> s = switch (1) { default -> () -> \"x\"; }; return s.get();", testInstance));
		EvaluationException e = assertThrows(EvaluationException.class, () -> expressionParser.evaluate("switch (2) { case 1 -> 1; default -> throw new IllegalStateException(); }", testInstance));
		assertInstanceOf(IllegalStateException.class, e.getCause());
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testResultType(EvaluationMode mode) throws ParseException {
		CodeParser parser = createParser();
		ExpressionParser expressionParser = createExpressionParser(mode);
		TestClass testInstance = new TestClass();
		// standalone: numeric promotion as for the conditional operator
		assertEquals(1L,	expressionParser.evaluate("switch (1) { case 1 -> 1; default -> 2L; }", testInstance));
		assertEquals(1.0,	parser.evaluate("var x = switch (1) { case 1 -> 1; default -> 2.5; }; return x;", testInstance));
		// with a target type, each result is assigned to it (constant narrowing to byte)
		assertEquals((byte) 1,	parser.evaluate("byte b = switch (1) { case 1 -> 1; default -> 2; }; return b;", testInstance));
		assertEquals(1,		parser.evaluate("Object o = switch (1) { case 1 -> 1; default -> 2L; }; return o;", testInstance));
		assertEquals("1",	parser.evaluate("return String.valueOf(switch (1) { case 1 -> 1; default -> 2L; });", testInstance));
	}

	/**
	 * Java gives a switch expression its target type only in assignment and invocation contexts (see
	 * {@link dd.kms.zenodot.v2.java.api.eval.Expectation}). The expected values have been checked with javac.
	 */
	@Test
	public void testResultTypeByContext() throws ParseException {
		CodeParser parser = createParser();
		TestClass testInstance = new TestClass();
		String sw = "switch (1) { case 1 -> 1; default -> 2L; }";
		// target type Object: the result 1 stays an Integer
		assertEquals(1,		parser.evaluate("Object o = (" + sw + "); return o;", testInstance));
		assertEquals(1,		parser.evaluate("return TestClass.id(" + sw + ");", testInstance));
		assertEquals(1,		parser.evaluate("Supplier<Object> s = () -> " + sw + "; return s.get();", testInstance));
		assertEquals(1,		parser.evaluate("Object o = new Object[] { " + sw + " }[0]; return o;", testInstance));
		assertEquals(1,		parser.evaluate("Object o = switch (1) { case 1 -> " + sw + "; default -> 3L; }; return o;", testInstance));
		assertEquals(1,		parser.evaluate("Object o = true ? " + sw + " : \"\"; return o;", testInstance));
		// no target type: the switch expression is a long
		assertEquals(1L,	parser.evaluate("Object o = (Object) " + sw + "; return o;", testInstance));
		assertEquals(1L,	parser.evaluate("Object o = (Object) (" + sw + "); return o;", testInstance));
		assertEquals(-1L,	parser.evaluate("Object o = -" + sw + "; return o;", testInstance));
		assertEquals(1L,	parser.evaluate("Object o = true ? " + sw + " : 3; return o;", testInstance));
		assertEquals(false,	parser.evaluate("Object o = !switch (1) { case 1 -> true; default -> false; }; return o;", testInstance));
		// a lambda still gets the type of a cast
		assertEquals(5,		parser.evaluate("Object s = (Supplier<Integer>) () -> 5; return ((Supplier<Integer>) s).get();", testInstance));
	}

	/**
	 * In expressions under dynamic typing, a member that the declared type lacks is resolved at runtime. The type of the
	 * switch expression is then that of the value.
	 */
	@Test
	public void testResultTypeUnderDynamicTyping() throws ParseException {
		ExpressionParser parser = createExpressionParser(EvaluationMode.DYNAMIC_TYPING);
		assertEquals(3,	parser.evaluate("switch (1) { case 1 -> object.length(); default -> 0; }", new TestClass()));
		assertEquals(0,	parser.evaluate("switch (2) { case 1 -> object.length(); default -> 0; }", new TestClass()));
	}

	/**
	 * The type of a switch expression is cached, but it depends on the declared types of the variables. In
	 * expressions under dynamic typing, they may differ between two executions of the switch expression: here, {@code m}
	 * is found in the runtime class of {@code s}, so {@code x} is an {@code int} in the first and a {@code long} in the
	 * second iteration. The cast makes the inner switch expression standalone, so its type is that of its results. The
	 * outer one is only needed for the statements.
	 */
	@Test
	public void testResultTypeDependsOnVariableTypes() throws ParseException {
		ExpressionParser parser = createExpressionParser(EvaluationMode.DYNAMIC_TYPING);
		String expression = "switch (1) { default -> { Object[] r = new Object[2]; int i = 0; "
			+ "for (Object s : sources) { var x = s.m(); r[i++] = (Object) switch (1) { case 1 -> x; default -> 'c'; }; } "
			+ "yield r; } }";
		assertArrayEquals(new Object[]{ 1, 1L }, (Object[]) parser.evaluate(expression, new TestClass()));
	}

	@Test
	public void testExhaustiveness() {
		// without an analysis, a missing case is noticed when no case matches, as in Java 14 to 20
		ExpressionParser dynamicParser = createExpressionParser(EvaluationMode.DYNAMIC_TYPING);
		EvaluationException e = assertThrows(EvaluationException.class, () -> dynamicParser.evaluate("switch (color) { case RED -> 1; }", new TestClass()));
		assertInstanceOf(IncompatibleClassChangeError.class, e.getCause());
		assertError("int x = switch (1) { case 1 -> 1; };",							"The switch expression does not cover all possible values: add a 'default' case");
		assertError("int x = switch (color) { case RED -> 1; };",					"add a 'default' case or cases for GREEN, BLUE");
		assertError("int x = switch (1) { default -> throw new RuntimeException(); };",	"The switch expression does not have any result expressions");
	}

	@Test
	public void testJumpStatements() throws ParseException {
		CodeParser parser = createParser();
		TestClass testInstance = new TestClass();
		// break leaves the switch statement, continue the enclosing loop
		assertEquals(19,	parser.evaluate("int sum = 0; for (int i = 0; i < 5; i++) { switch (i) { case 1: continue; case 3: sum += 10; break; } sum += i; } return sum;", testInstance));
		assertError("break;",											"'break' outside of a loop or switch");
		assertError("continue;",										"'continue' outside of a loop");
		assertError("switch (1) { case 1: continue; }",				"'continue' outside of a loop");
		assertError("yield 1;",										"'yield' outside of a switch expression");
		// with a result, so that the missing result is no error
		assertError("for (int i = 0; ; i++) { int x = switch (i) { default -> { if (i > 0) break; yield 1; } }; }",		"'break' cannot leave a switch expression");
		assertError("for (int i = 0; ; i++) { int x = switch (i) { default -> { if (i > 0) continue; yield 1; } }; }",	"'continue' cannot leave a switch expression");
		assertError("int k = 1; int x = switch (k) { default -> { if (k > 0) return; yield 1; } };",					"'return' cannot leave a switch expression");
		// a lambda body starts afresh
		assertError("int x = switch (1) { default -> { Supplier<Integer> s = () -> { yield 1; }; yield 2; } };",	"'yield' outside of a switch expression");
		assertEquals(1,		parser.evaluate("int x = switch (1) { default -> { Supplier<Integer> s = () -> { return 1; }; yield s.get(); } }; return x;", testInstance));
		assertError("for (;;) { Runnable r = () -> { break; }; }",	"'break' outside of a loop or switch");
	}

	/**
	 * The error has the range of the statement instead of position 0, which the runtime check had
	 */
	@Test
	public void testJumpErrorPosition() {
		String code = "int a = 1; break;";
		ParseException e = assertThrows(ParseException.class, () -> createParser().evaluate(code, new TestClass()));
		assertEquals(code.indexOf("break"), e.getPosition());
		// without an analysis
		String expression = "switch (1) { default -> { int a = 1; break; } }";
		ParseException e2 = assertThrows(ParseException.class, () -> createExpressionParser(EvaluationMode.DYNAMIC_TYPING).evaluate(expression, new TestClass()));
		assertEquals(expression.indexOf("break"), e2.getPosition());
	}

	@Test
	public void testYieldAsName() throws ParseException {
		CodeParser parser = createParser();
		TestClass testInstance = new TestClass();
		assertEquals(3,		parser.evaluate("int yield = 1; yield = 2; yield++; return yield;", testInstance));
		assertEquals(4,		parser.evaluate("int[] yield = { 1 }; yield[0] += 3; return yield[0];", testInstance));
		assertEquals(5,		parser.evaluate("int yield = 5; return switch (1) { default -> { yield yield; } };", testInstance));
		assertEquals(-1,	parser.evaluate("return switch (1) { default -> { yield -1; } };", testInstance));
		// as in Java, "yield(...)" is a yield statement, not a call
		assertError("yield(1);",	"'yield' outside of a switch expression");
	}

	@Test
	public void testSyntaxErrors() {
		assertError("switch (1) { case 1 -> {} case 2: }",	"All cases of a switch must use either ':' or '->'");
		assertError("switch (1) { int x = 1; }",				"Expected 'case', 'default' or '}'");
		assertError("switch (1) { case 1 }",					"Expected ':' or '->'");
	}

	/**
	 * A case may use a variable whose declaration in a previous case has been skipped (see the concept)
	 */
	@Test
	public void testSkippedDeclarations() throws ParseException {
		CodeParser parser = createParser();
		TestClass testInstance = new TestClass();
		String code = "switch (k) { case 1: int x = 1, y[] = { 2 }; var s = \"a\"; break; case 2: x = 2; y = new int[]{ 3 }; s = \"b\"; return s + x + y[0]; } return \"-\";";
		assertEquals("b23",	parser.evaluate("int k = 2; " + code, testInstance));
		assertEquals("-",	parser.evaluate("int k = 1; " + code, testInstance));
		// the variable is declared once, also if its declaration is executed
		assertEquals(3,		parser.evaluate("int k = 1; switch (k) { case 1: int x = 1; case 2: x = 3; return x; } return 0;", testInstance));
		// a skipped var declaration is analysed types-only: its initializer is not executed
		testInstance.counter = 0;
		assertEquals(5,		parser.evaluate("switch (2) { case 1: var n = increment(); break; case 2: n = 5; return n; } return 0;", testInstance));
		assertEquals(0,		testInstance.counter);
		// the scope ends with the switch block
		assertError("switch (1) { case 1: int x = 1; } x = 2;",	"Cannot resolve symbol 'x'");
	}

	@Test
	public void testCompletion() throws ParseException {
		assertEquals(ImmutableList.of("BLUE", "GREEN", "RED"),	getCompletions("switch (color) { case "));
		assertEquals("GREEN",		getFirstCompletion("switch (color) { case RED: break; case G"));
		assertEquals("GREEN",		getFirstCompletion("switch (color) { case RED -> {} case G"));
		assertEquals("length()",	getFirstCompletion("switch (1) { case 1: break; case 2: \"x\".len"));
		assertEquals("length()",	getFirstCompletion("int x = switch (1) { case 1 -> 2; default -> \"x\".len"));
		assertEquals("FIVE",		getFirstCompletion("switch (1) { case TestClass.FI"));
	}

	@Test
	public void testLabelsAreConstructUses() throws Exception {
		List<Object> accessedConstructs = new ArrayList<>();
		CodeParser parser = Parsers.createCodeParser(createSettings(EvaluationMode.STATIC_TYPING)
			.extension((grammar, resolver) -> resolver.accessListener(access -> accessedConstructs.add(access.getConstruct())))
			.build());
		String code = "switch (color) { case RED: return 1; case TestClass.Color.GREEN: return 2; } return 0;";
		List<Object> constructs = parser.getConstructs(code, new TestClass()).getUses().stream()
			.map(ConstructUse::getConstruct)
			.collect(Collectors.toList());
		assertTrue(constructs.contains(TestClass.Color.class.getField("RED")), constructs.toString());
		assertTrue(constructs.contains(TestClass.Color.class.getField("GREEN")), constructs.toString());
		assertEquals(2, parser.evaluate(code, new TestClass()));
		// Java compares enum constants without reading the fields
		assertFalse(accessedConstructs.contains(TestClass.Color.class.getField("RED")), accessedConstructs.toString());
		assertFalse(accessedConstructs.contains(TestClass.Color.class.getField("GREEN")), accessedConstructs.toString());
		/*
		 * Other labels are evaluated like expressions. Reading a static field may initialize its class, so the access
		 * listeners are called, although Java would use the value of a constant without reading the field.
		 */
		accessedConstructs.clear();
		assertEquals(1, parser.evaluate("switch (5) { case TestClass.FIVE: return 1; } return 0;", new TestClass()));
		assertTrue(accessedConstructs.contains(TestClass.class.getField("FIVE")), accessedConstructs.toString());
	}

	private static void assertError(String code, String expectedMessage) {
		ParseException e = assertThrows(ParseException.class, () -> createParser().evaluate(code, new TestClass()));
		assertTrue(e.getMessage().contains(expectedMessage), e.getMessage());
	}

	private static List<String> getCompletions(String code) throws ParseException {
		return createParser().getCompletions(code, code.length(), new TestClass()).stream()
			.map(CodeCompletion::getTextToInsert)
			.sorted()
			.collect(Collectors.toList());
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
		return Parsers.createCodeParser(createSettings(EvaluationMode.STATIC_TYPING).build());
	}

	private static ExpressionParser createExpressionParser(EvaluationMode mode) {
		return Parsers.createExpressionParser(createSettings(mode).build());
	}

	private static ParserSettingsBuilder createSettings(EvaluationMode mode) {
		return ParserSettingsBuilder.create()
			.evaluationMode(mode)
			.importClasses(Arrays.<Class<?>>asList(Supplier.class, TestClass.class, TestClass.Color.class))
			.minimumFieldAccessModifier(AccessModifier.PACKAGE_PRIVATE)
			.minimumMethodAccessModifier(AccessModifier.PACKAGE_PRIVATE);
	}

	public static class TestClass
	{
		public static final int	FIVE	= 5;

		public enum Color
		{
			RED, GREEN, BLUE { @Override public String toString() { return "blue"; } }
		}

		final Color		color		= Color.GREEN;
		final Color		blue		= Color.BLUE;
		final String	nullString	= null;
		final Color		nullColor	= null;
		final Integer	nullInteger	= null;
		final Object	object		= "abc";
		int				counter;

		int increment() {
			return ++counter;
		}

		static Object id(Object o) {
			return o;
		}

		final Object[]	sources		= { new IntSource(), new LongSource() };
	}

	public static class IntSource
	{
		public int m() {
			return 1;
		}
	}

	public static class LongSource
	{
		public long m() {
			return 1L;
		}
	}
}
