package dd.kms.zenodot.tests.v2;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.ParserBuilder;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.SyntaxException;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Code for which the rules of Java are easy to miss. The expected results are those of Java.
 */
public class JavaSemanticsTest
{
	/**
	 * Code that is not executed must not change variables
	 */
	@Test
	public void testSkippedCodeHasNoEffect() throws ParseException {
		assertArrayEquals(new int[]{ 1, 2, 3, 4, 5, 6 }, (int[]) evaluate(
			"int[] a = { 1, 3, 5 }; int[] b = { 2, 4, 6 }; int[] r = new int[6]; int i = 0, j = 0, k = 0;"
				+ "while (i < 3 && j < 3) { r[k++] = a[i] <= b[j] ? a[i++] : b[j++]; }"
				+ "while (i < 3) { r[k++] = a[i++]; } while (j < 3) { r[k++] = b[j++]; } return r;"));
		assertEquals(0, evaluate("int i = 0, j = 0; int x = true ? i++ : j++; return j;"));
		assertEquals(5, evaluate("int[] n = { 0 }; int c = 5; Runnable r = () -> { n[0] = c++; }; return c;"));
		assertEquals(1, evaluate("int n = 1; int x = switch (n) { case 1 -> 5; default -> n++; }; return n;"));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testSkippedOperandInExpression(EvaluationMode mode) throws ParseException {
		Variables variables = Variables.create().createVariable("i", 1, false).createVariable("j", 1, false);
		ExpressionParser parser = createBuilder(mode).variables(variables).createExpressionParser();
		assertEquals(2, parser.evaluate("(true ? i++ : j++) + j"));
		assertEquals(true, parser.evaluate("i == 2 || j++ == 5"));
		assertEquals(1, variables.getValue("j"));
		assertEquals(1, parser.evaluate("j"));
	}

	@Test
	public void testNullIsNoCondition() {
		assertThrown(NullPointerException.class, "Boolean b = null; if (b && true) { return 1; } return 2;");
		assertThrown(NullPointerException.class, "Boolean b = null; if (b || true) { return 1; } return 2;");
	}

	/**
	 * JLS 15.25: the type of a conditional depends on both operands and on constants
	 */
	@Test
	public void testTypeOfConditional() throws ParseException {
		assertEquals("x",	evaluate("boolean c = true; return \"\" + (c ? 'x' : 0);"));
		assertEquals("120",	evaluate("boolean c = true; int i = 0; return \"\" + (c ? 'x' : i);"));
		assertEquals("x",	evaluate("int n = 1; return \"\" + switch (n) { case 0 -> 1; case 1 -> 'x'; default -> 2; };"));
		assertEquals(Short.class,	evaluate("boolean c = true; short s = 1; byte b = 2; Object o = c ? s : b; return o.getClass();"));
		assertEquals(Byte.class,	evaluate("boolean c = true; byte b = 2; Byte boxed = 3; Object o = c ? b : boxed; return o.getClass();"));
		assertThrown(NullPointerException.class, "java.util.Map<String, Integer> m = new java.util.HashMap<>(); boolean c = true; Integer r = c ? m.get(\"a\") : 0; return r;");
		assertThrown(NullPointerException.class, "Integer n = null; int k = 1; Integer r = switch (k) { case 1 -> n; default -> 0; }; return r + 1;");
		assertEquals((byte) 1, evaluate("int k = 1; Byte b = switch (k) { default -> 1; }; return b;"));
	}

	/**
	 * The common type of two interfaces is an interface both extend or {@code Object}
	 */
	@Test
	public void testCommonTypeOfInterfaces() throws ParseException {
		assertEquals("a",	evaluate("var o = value > 1 ? names : path; return o.iterator().next();"));
		assertEquals("a",	evaluate("for (var x : value > 1 ? names : path) { return x; } return null;"));
		assertEquals(false,	evaluate("var o = value > 1 ? names : runnable; return o.equals(null);"));
		assertThrows(SemanticException.class, () -> evaluate("var o = value > 1 ? names : runnable; return o.iterator();"));
	}

	@Test
	public void testObjectsAreNotNarrowed() throws ParseException {
		assertThrown(ClassCastException.class, "Object o = 5000000000L; int i = o; return i;");
		assertThrown(ClassCastException.class, "Object o = 5000000000L; int i = (int) o; return i;");
		assertThrown(ClassCastException.class, "Object o = 1.5; Integer i = (Integer) o; return i;");
		assertThrown(ClassCastException.class, "Object o = \"a\"; int i = (int) o; return i;");
		assertThrown(ClassCastException.class, "Object[] a = { 5000000000L }; for (int i : a) { return i; } return 0;");
		assertEquals(5, evaluate("Object o = 5; int i = (int) o; return i;"));
		assertEquals(5, evaluate("Object o = 5; int i = o; return i;"));
	}

	@Test
	public void testStringConstantsAreIdentical() throws ParseException {
		assertEquals(true,	evaluate("String a = \"x\"; return \"x\" == a;"));
		assertEquals(true,	evaluate("return \"ab\" == \"a\" + \"b\";"));
		assertEquals(false,	evaluate("String a = \"a\"; return \"ab\" == a + \"b\";"));
		assertEquals(true,	createBuilder(EvaluationMode.STATIC_TYPING).createCodeParser().evaluate("return text == \"constant\";", new Host()));
		assertEquals(" ",	evaluate("return \"\\s\";"));
	}

	/**
	 * The type of the argument, not its value, determines whether it is the array of the variadic parameter
	 */
	@Test
	public void testVariadicArguments() throws ParseException {
		assertEquals(1,	evaluate("String s = null; return java.util.Arrays.asList(s).size();"));
		assertEquals(1,	evaluate("Object o = new String[]{ \"a\", \"b\" }; return java.util.Arrays.asList(o).size();"));
		assertEquals(2,	evaluate("String[] a = { \"a\", \"b\" }; return java.util.Arrays.asList(a).size();"));
		assertEquals(1,	evaluate("return count((Object) null);"));
		assertEquals(-1,	evaluate("return count(null);"));
		assertEquals(1,	evaluate("java.util.function.Function<Object, Integer> f = this::count; return f.apply(new String[]{ \"a\", \"b\" });"));
		assertEquals(1,	evaluate("int size(Object... objects) { return objects.length; } Object o = new String[]{ \"a\", \"b\" }; return size(o);"));
	}

	/**
	 * JLS 15.26.1: the target of an assignment is evaluated first, but accessed after the right side has been evaluated
	 */
	@Test
	public void testAssignmentTargetIsNotRead() throws ParseException {
		assertEquals(1, evaluate("int[] a = new int[1]; int n = 0; try { a[5] = ++n; } catch (ArrayIndexOutOfBoundsException e) { } return n;"));
		assertEquals(1, evaluate("int[] a = null; int n = 0; try { a[0] = ++n; } catch (NullPointerException e) { } return n;"));
		assertEquals(1, evaluate("Host h = null; int n = 0; try { h.value = ++n; } catch (NullPointerException e) { } return n;"));
		assertEquals("Index 3 out of bounds for length 1", evaluate("int[] a = new int[1]; try { a[3] = 1; } catch (ArrayIndexOutOfBoundsException e) { return e.getMessage(); } return null;"));
		assertEquals("Index 3 out of bounds for length 1", evaluate("int[] a = new int[1]; try { return a[3]; } catch (ArrayIndexOutOfBoundsException e) { return e.getMessage(); }"));
		assertThrown(ArrayStoreException.class, "Object[] a = new String[1]; a[0] = 5;");
		assertThrown(NullPointerException.class, "Integer n = null; int[] a = new int[n];");
	}

	@Test
	public void testBoxedArguments() throws ParseException {
		assertEquals(3.0,	evaluate("Integer i = 9; return Math.sqrt(i);"));
		assertEquals(9.0,	evaluate("Integer i = 9; return Math.max(i, 2.5);"));
	}

	@Test
	public void testConstantsAreNarrowed() throws ParseException {
		assertEquals((byte) -1,	evaluate("byte b = -1; return b;"));
		assertEquals('b',		evaluate("char c = 'a' + 1; return c;"));
		assertEquals((byte) 97,	evaluate("byte b = 'a'; return b;"));
		assertEquals((short) 3,	evaluate("Short s = (byte) 3; return s;"));
		assertEquals("a",		evaluate("byte b = -1; switch (b) { case -1: return \"a\"; case 1 + 1: return \"b\"; } return \"c\";"));
		assertThrows(SemanticException.class, () -> evaluate("byte b = 128; return b;"));
		assertThrows(SemanticException.class, () -> evaluate("byte b = (Integer) 1; return b;"));
		assertThrows(SemanticException.class, () -> evaluate("int i = 1; byte b = i; return b;"));
		assertThrows(SemanticException.class, () -> evaluate("int i = 1; switch (i) { case 1 + 1: return 1; case 2: return 2; } return 3;"));
	}

	@Test
	public void testLambdasForTypeVariables() throws ParseException {
		assertEquals(1,	evaluate("int[] n = { 0 }; List<Runnable> l = new ArrayList<>(); l.add(() -> n[0]++); l.get(0).run(); return n[0];"));
		assertEquals(6,	evaluate("Map<String, UnaryOperator<Integer>> m = new HashMap<>(); m.put(\"a\", x -> x + 1); return m.get(\"a\").apply(5);"));
		assertEquals(8,	evaluate("List<Function<Integer, Integer>> l = Arrays.asList(x -> x + 1, x -> x * 2); return l.get(1).apply(l.get(0).apply(3));"));
	}

	/**
	 * An argument determines the type variables for the next one if only one method is possible
	 */
	@Test
	public void testPreviousArgumentDeterminesLambdaParameter() throws ParseException {
		assertEquals("a", evaluate("List<String> l = new ArrayList<>(Arrays.asList(\"ccc\", \"a\", \"bb\")); Collections.sort(l, Comparator.comparing(s -> s.length())); return l.get(0);"));
	}

	/**
	 * JLS 15.27.2: the body of a lambda decides between functional methods with and without a result
	 */
	@Test
	public void testOverloadsForLambdas() throws ParseException {
		assertEquals("callable 5",	evaluate("return submit(() -> 5);"));
		assertEquals("callable 5",	evaluate("return submit(() -> { return 5; });"));
		assertEquals("runnable",	evaluate("return submit(() -> { });"));
		assertEquals("runnable",	evaluate("int[] n = { 0 }; return submit(() -> { if (n[0] == 0) { return; } n[0]++; });"));
		assertEquals("callable 7",	evaluate("return submit(() -> value);"));
		assertEquals("callable 1",	evaluate("return submit(() -> count(null, null) - 1);"));
		assertEquals("callable 2",	evaluate("return submit(() -> count(null, null));"));
		assertEquals("runnable",	evaluate("return submit(() -> doNothing());"));
		assertEquals("callable 3",	evaluate("return submit(() -> { while (true) { return 3; } });"));
		assertEquals("callable 4",	evaluate("return submit(() -> { try { return 4; } finally { doNothing(); } });"));
	}

	@Test
	public void testLambdaMustReturnValueOnEachPath() {
		SemanticException e = assertThrows(SemanticException.class, () -> evaluate("int i = 1; Supplier<Integer> s = () -> { if (i == 2) { return 1; } }; return s.get();"));
		assertTrue(e.getMessage().contains("must return a value"), e.getMessage());
		assertThrows(SemanticException.class, () -> evaluate("Runnable r = () -> { return 1; };"));
		assertThrows(SemanticException.class, () -> evaluate("Supplier<Integer> s = () -> { return \"a\"; };"));
	}

	/**
	 * The proxy of a lambda must not hide the exception that the lambda has thrown
	 */
	@Test
	public void testCheckedExceptionInLambda() throws ParseException {
		String code = "Arrays.asList(1).forEach(i -> { throw new java.io.IOException(\"x\"); });";
		assertThrown(IOException.class, code);
		assertEquals("x", evaluate("try { " + code + " } catch (java.io.IOException e) { return e.getMessage(); } return null;"));
	}

	@Test
	public void testArrayClone() throws ParseException {
		assertEquals(1,	evaluate("int[] a = { 1, 2 }; int[] b = a.clone(); b[0] = 5; return a[0];"));
		assertThrown(NullPointerException.class, "int[] a = null; a.clone();");
	}

	@Test
	public void testFinalVariableWithoutInitializer() throws ParseException {
		assertEquals(5,	evaluate("final int x; if (value == 7) { x = 5; } else { x = 6; } return x;"));
		assertEquals(3,	evaluate("int sum = 0; for (int i = 0; i < 3; i++) { final int x; x = i; sum += x; } return sum;"));
		assertThrown(IllegalStateException.class, "final int x; x = 5; x = 6;");
	}

	@Test
	public void testStringIsAppendedToObject() throws ParseException {
		assertEquals("ab",	evaluate("Object o = \"a\"; o += \"b\"; return o;"));
		assertThrows(SemanticException.class, () -> evaluate("Integer i = 1; i += \"b\";"));
	}

	@Test
	public void testExpressionsThatAreNoStatements() throws ParseException {
		for (String expression : ImmutableList.of("value == 6", "value", "5", "-value", "(value = 5)", "value > 1 ? 1 : 2", "this")) {
			SyntaxException e = assertThrows(SyntaxException.class, () -> evaluate(expression + ";"), expression);
			assertTrue(e.getMessage().contains("Not a statement"), e.getMessage());
		}
		evaluate("value = 6; value++; --value; doNothing(); new Host(); value += 1;");
		for (String loop : ImmutableList.of("for (int i = 0; i < 2; i + 1) {}", "for (value; value < 2; ) {}", "for (value = 1, 5; value < 2; value++) {}", "for (; value < 2; value++, value) {}")) {
			SyntaxException e = assertThrows(SyntaxException.class, () -> evaluate(loop), loop);
			assertTrue(e.getMessage().contains("Not a statement"), e.getMessage());
		}
		assertEquals(3, evaluate("int sum = 0; for (value = 1, doNothing(); value < 3; sum += value, value++) {} return sum;"));
	}

	/**
	 * What follows a name in parentheses decides whether it is a cast
	 */
	@Test
	public void testNameInParentheses() throws ParseException {
		assertEquals(1,		evaluate("int[] arr = { 1 }; return (arr)[0];"));
		assertEquals("a",	evaluate("Object o = \"a\"; return (String) o;"));
		assertEquals(3,		evaluate("int a = 1; int b = 2; return (a) + b;"));
	}

	/*
	 * Variables of the host
	 */
	@Test
	public void testVariablesHaveTheirDeclaredType() throws ParseException {
		Variables variables = Variables.create()
			.createVariable("x", double.class, 7, false)
			.createVariable("n", long.class, Integer.MAX_VALUE, false)
			.createVariable("boxed", Long.class, 5, false);
		ExpressionParser parser = createBuilder(EvaluationMode.MIXED).variables(variables).createExpressionParser();
		assertEquals(3.5, parser.evaluate("x / 2"));
		assertEquals(1L + Integer.MAX_VALUE, parser.evaluate("n + 1"));
		assertEquals(5L, variables.getValue("boxed"));
		variables.setValue("x", 9);
		assertEquals(4.5, parser.evaluate("x / 2"));
		assertThrows(IllegalArgumentException.class, () -> variables.setValue("x", null));
		assertThrows(IllegalArgumentException.class, () -> variables.setValue("n", 1.5));
		assertThrows(IllegalArgumentException.class, () -> Variables.create().createVariable("i", int.class, null, false));
	}

	@Test
	public void testVariableCreatedWithNull() throws ParseException {
		Variables variables = Variables.create().createVariable("z", null, false);
		CodeParser parser = createBuilder(EvaluationMode.STATIC_TYPING).variables(variables).createCodeParser();
		assertNull(parser.evaluate("return z;"));
		assertEquals("a", parser.evaluate("z = \"a\"; return z;"));
		assertEquals("a", variables.getValue("z"));
	}

	@Test
	public void testVariableChangedByCalledCode() throws ParseException {
		Variables variables = Variables.create().createVariable("n", 1, false);
		Runnable increment = () -> variables.setValue("n", (Integer) variables.getValue("n") + 1);
		variables.createVariable("increment", Runnable.class, increment, true);
		CodeParser parser = createBuilder(EvaluationMode.STATIC_TYPING).variables(variables).createCodeParser();
		assertEquals(4, parser.evaluate("n++; increment.run(); return ++n;"));
		assertEquals(4, variables.getValue("n"));
	}

	private static void assertThrown(Class<? extends Exception> expected, String code) {
		EvaluationException e = assertThrows(EvaluationException.class, () -> evaluate(code), code);
		assertSame(expected, e.getCause().getClass(), code);
	}

	private static Object evaluate(String code) throws ParseException {
		return createBuilder(EvaluationMode.STATIC_TYPING).createCodeParser().evaluate(code, new Host());
	}

	private static ParserBuilder createBuilder(EvaluationMode mode) {
		ParserSettings settings = ParserSettingsBuilder.create()
			.evaluationMode(mode)
			.importPackages("java.util", "java.util.function")
			.importClasses(Host.class)
			.build();
		return Parsers.createParserBuilder(settings);
	}

	public static class Host
	{
		public int		value	= 7;
		public String	text	= "constant";

		public List<String>	names		= Collections.singletonList("a");
		public Path			path		= Paths.get("b");
		public Runnable		runnable	= () -> {};

		public int count(Object... objects) {
			return objects == null ? -1 : objects.length;
		}

		public void doNothing() {}

		public String submit(Runnable runnable) {
			runnable.run();
			return "runnable";
		}

		public String submit(Callable<?> callable) throws Exception {
			return "callable " + callable.call();
		}
	}
}
