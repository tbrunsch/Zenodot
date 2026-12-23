package dd.kms.zenodot.tests.v2;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.core.eval.AbortReason;
import dd.kms.zenodot.v2.core.parser.Diagnostic;
import dd.kms.zenodot.v2.java.api.*;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.result.CodeCompletionType;
import dd.kms.zenodot.v2.java.api.result.ExecutableArgumentInfo;
import dd.kms.zenodot.v2.java.api.result.codecompletions.CodeCompletionMethod;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.common.GeneralizedExecutable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntSupplier;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Methods declared at the top level of a script. See the concept, section "Methods".
 */
public class ScriptMethodTest
{
	/*
	 * Calls
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testCall(EvaluationMode mode) throws ParseException {
		assertResult(mode, 6,		"int twice(int x) { return 2 * x; } return twice(3);");
		// before the declaration, and methods that call each other
		assertResult(mode, 6,		"return twice(3); int twice(int x) { return 2 * x; }");
		assertResult(mode, true,	"boolean even(int n) { return n == 0 || odd(n - 1); } boolean odd(int n) { return n != 0 && even(n - 1); } return even(10);");
		assertResult(mode, 120,		"int factorial(int n) { if (n <= 1) { return 1; } return n * factorial(n - 1); } return factorial(5);");
		assertResult(mode, "ab",	"import java.util.List; import java.util.ArrayList; void add(List<String> l, String s) { l.add(s); } List<String> l = new ArrayList<>(); add(l, \"a\"); add(l, \"b\"); return String.join(\"\", l);");
		assertResult(mode, 3,		"int[] create(int n)\n{ return new int[n]; }\nreturn create(3).length;");
		assertResult(mode, 1,		"int f() { try { return 1; } finally { } } return f();");
		assertResult(mode, null,	"void f() { return; } f();");
		// return leaves the loop and the method, but not the script
		assertResult(mode, 12,		"int f() { while (true) { for (;;) { return 2; } } } int r = f(); return r + 10;");
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testOverloadsAndVarArgs(EvaluationMode mode) throws ParseException {
		String overloads = "String f(int a) { return \"int\"; } String f(long a) { return \"long\"; } String f(Object a) { return \"Object\"; } String f(int a, int b) { return \"int, int\"; } ";
		assertResult(mode, "int",		overloads + "return f(1);");
		assertResult(mode, "long",		overloads + "return f(1L);");
		assertResult(mode, "Object",	overloads + "return f(\"a\");");
		assertResult(mode, "int, int",	overloads + "return f(1, 2);");
		String varArgs = "int f(String s, int... a) { return a.length; } ";
		assertResult(mode, 0,			varArgs + "return f(\"\");");
		assertResult(mode, 3,			varArgs + "return f(\"\", 1, 2, 3);");
		assertResult(mode, 2,			varArgs + "return f(\"\", new int[]{ 1, 2 });");
		assertResult(mode, 2,			"int f(int a[], final int b) { return a.length + b; } return f(new int[1], 1);");
		assertError(mode, varArgs + "return f(1);",	"No method 'f' matches the given arguments");
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testConversions(EvaluationMode mode) throws ParseException {
		assertResult(mode, 3L,			"long f(long x) { return x; } return f(3);");
		assertResult(mode, (byte) 1,	"byte f() { return 1; } return f();");
		assertResult(mode, 5,			"int f(Integer x) { return x; } return f(5);");
		// lambdas as argument and result
		assertResult(mode, 7,			"int f(java.util.function.IntSupplier s) { return s.getAsInt(); } return f(() -> 7);");
		assertResult(mode, 8,			"java.util.function.IntSupplier f(int x) { return () -> x + 1; } return f(7).getAsInt();");
		assertResult(mode, 3,			"int f(java.util.function.ToIntFunction<String> s) { return s.applyAsInt(\"abc\"); } return f(String::length);");
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testCallFromLambda(EvaluationMode mode) throws ParseException {
		assertResult(mode, 12,	"int twice(int x) { return 2 * x; } return java.util.stream.IntStream.of(1, 2, 3).map(x -> twice(x)).sum();");
		IntSupplier supplier = (IntSupplier) createParser(mode).evaluate("int n = 1; int next() { n++; return n; } java.util.function.IntSupplier s = () -> next(); return s;", new TestClass());
		// after the run
		assertEquals(2, supplier.getAsInt());
		assertEquals(3, supplier.getAsInt());
	}

	/*
	 * Variables
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testScriptVariables(EvaluationMode mode) throws ParseException {
		assertResult(mode, 20,	"int factor = 10; int f(int x) { return factor * x; } return f(2);");
		// the current value, and changes by the method
		assertResult(mode, 3,	"int count = 0; void inc() { count++; } inc(); count++; inc(); return count;");
		// parameters and local variables shadow script variables
		assertResult(mode, 21,	"int x = 1; int f(int x) { x *= 10; return x; } return f(2) + x;");
		assertResult(mode, 6,	"int x = 1; int f() { int x = 5; return x; } return f() + x;");
		// the variables of the caller are not visible
		assertResult(mode, 1,	"int x = 1; int f() { return x; } int g() { int x = 2; return f(); } return g();");
		assertResult(mode, 1,	"int x = 1; int f() { return x; } int g(int x) { return f(); } return g(2);");
		assertError(mode, "int f() { return y; } void g() { int y = 1; f(); } g();",	"Cannot resolve symbol 'y'");
		assertError(mode, "int f() { return y; } { int y = 1; f(); }",					"Cannot resolve symbol 'y'");
		assertError(mode, "int f(int a) { int a = 1; return a; } f(1);",				"Variable 'a' is already defined");
		assertError(mode, "int f(int a, int a) { return a; } f(1, 2);",					"Variable 'a' is already defined");
		assertError(mode, "final int x = 1; void f() { x = 2; } f();",					"");
	}

	/**
	 * Only the variables declared before the method are visible, wherever it is called. {@code field} is a field of
	 * {@code this}, which must not be used by one run and hidden by the other.
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testDeclarationOrder(EvaluationMode mode) throws ParseException {
		assertResult(mode, 7,	"int f() { return field; } int field = 1; return f();");
		assertResult(mode, 1,	"int field = 1; int f() { return field; } return f();");
		assertError(mode, "int f() { return y; } int y = 1; return f();",				"Cannot resolve symbol 'y'");
		String message = "Variable 'field' has not been declared yet when 'f' is called";
		assertError(mode, "f(); int field = 1; int f() { return field; }",				message);
		assertError(mode, "int g() { return f(); } g(); int field = 1; int f() { return field; }",	message);
		// not used or shadowed
		assertResult(mode, 5,	"int r = f(5); int field = 1; int f(int field) { return field; } return r;");
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testUserVariables(EvaluationMode mode) throws ParseException {
		Variables variables = Variables.create();
		variables.createVariable("user", 5, false);
		CodeParser parser = createParser(mode, variables);
		assertEquals(6, parser.evaluate("int f() { user++; return user; } return f();", new TestClass()));
		assertEquals(6, variables.getValue("user"));
		assertEquals(1, parser.evaluate("int f(int user) { return user; } return f(1);", new TestClass()));
		assertEquals(2, parser.evaluate("int user = 2; int f() { return user; } return f();", new TestClass()));
		// the script variable is declared after the method
		assertEquals(6, parser.evaluate("int f() { return user; } int user = 2; return f();", new TestClass()));
	}

	/*
	 * Lookup
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testLookup(EvaluationMode mode) throws ParseException {
		assertResult(mode, "script",	"String name() { return \"script\"; } return name();");
		assertResult(mode, "this",		"String name() { return \"script\"; } return this.name();");
		// the name decides, not the parameters
		assertError(mode, "String name(int x) { return \"script\"; } return name();",	"No method 'name' matches the given arguments");
		assertResult(mode, "this7",		"String f() { return name() + field; } return f();");
		assertResult(mode, -1,			"import static java.lang.Math.*; int abs(int x) { return -1; } return abs(5);");
		assertError(mode, "int f() { return 1; } return this.f();",	"'this' has no method 'f'. Call the method of the script without 'this'.");
		assertError(mode, "int f(int x) { return 1; } java.util.function.IntUnaryOperator o = this::f;",	"'this' has no method 'f'. Use a lambda to refer to the method of the script, e.g. x -> f(x).");
	}

	/*
	 * Declarations
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testModifiers(EvaluationMode mode) throws ParseException {
		assertResult(mode, 3,	"int n = 1; public static final int f() { return n; } private int g() { return 1; } protected strictfp int h() { return 1; } return f() + g() + h();");
		assertResult(mode, 15,	"private static final int A = 1; public int b = 2; static volatile int c = 4; protected transient int d = 8; return A + b + c + d;");
		assertError(mode, "private static final int A = 1; A = 2;",		"");
		assertError(mode, "synchronized void f() { }",					"Modifier 'synchronized' is not allowed here");
		assertError(mode, "abstract int f();",							"Modifier 'abstract' is not allowed here");
		assertError(mode, "synchronized int x = 1;",					"Modifier 'synchronized' is not allowed here");
		assertError(mode, "volatile int f() { return 1; }",				"Modifier 'volatile' is not allowed here");
		assertError(mode, "if (true) { private int x = 1; }",			"Modifier 'private' is only allowed at the top level of the script");
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testInvalidDeclarations(EvaluationMode mode) {
		assertError(mode, "int f(int x) { return 1; } int f(int y) { return 2; }",	"Method 'f(int)' is already defined");
		assertError(mode, "int f(int... x) { return 1; } int f(int[] y) { return 2; }",	"is already defined");
		assertError(mode, "{ int f() { return 1; } }",						"Methods can only be declared at the top level of the script.");
		assertError(mode, "void g() { int f() { return 1; } }",				"Methods can only be declared at the top level of the script.");
		assertError(mode, "<T> T first(java.util.List<T> l) { return l.get(0); }",	"Generic methods are not supported. Use concrete types or Object.");
		assertError(mode, "public static <T extends Comparable<T>, U> void f(T t) { }",	"Generic methods are not supported. Use concrete types or Object.");
		assertError(mode, "void f(int... a, int b) { }",					"Only the last parameter can have a variable number of arguments");
		assertError(mode, "void f(void a) { }",								"Parameters cannot be of type void");
		assertError(mode, "var f() { return 1; }",							"'var' is not allowed in the signature of a method");
		assertError(mode, "int f(); return 1;",								"Expected '{', but found ';'");
		assertError(mode, "Unknown f() { return null; }",					"Unknown class 'Unknown'");
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testThrows(EvaluationMode mode) throws ParseException {
		assertResult(mode, "x",	"void f() throws java.io.IOException, IllegalStateException { throw new java.io.IOException(\"x\"); } try { f(); } catch (java.io.IOException e) { return e.getMessage(); } return null;");
		assertError(mode, "void f() throws Unknown { }",	"Unknown class 'Unknown'");
		assertError(mode, "void f() throws String { }",		"Expected a Throwable, but found 'java.lang.String'");
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testReturn(EvaluationMode mode) {
		assertError(mode, "void f() { return 1; } f();",					"Method 'f' is void and cannot return a value");
		assertError(mode, "int f() { return; } f();",						"Method 'f' must return a value of type 'int'");
		assertError(mode, "int f() { return \"a\"; } f();",					"Cannot assign a value of type 'java.lang.String' to type 'int'");
		assertError(mode, "int f(boolean b) { if (b) { return 1; } } f(false);",	"Method 'f' ended without returning a value");
		// the script must not be able to continue without the value
		assertError(mode, "int f() { } try { f(); } catch (Throwable t) { }",	"Method 'f' ended without returning a value");
		assertError(mode, "void f() { } int x = f();",						"Expected an expression, but found an expression of type void");
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testMain(EvaluationMode mode) throws ParseException {
		String message = "Method 'main' is not called automatically. Write its statements directly.";
		TestClass testInstance = new TestClass();
		assertError(mode, "public static void main(String[] args) { setField(1); }", message);
		assertError(mode, "import java.util.*; static int n = setField(1); int f() { return 1; } static void main(String[] args) { };", message);
		assertEquals(7, testInstance.field);
		assertResult(mode, 1,		"int main() { return 1; } return main();");
		assertResult(mode, null,	"int main() { return 1; } int x = 1 + main();");
		assertResult(mode, null,	"int f() { return 1; }");
	}

	/**
	 * A forgotten semicolon does not turn a call into a method
	 */
	@Test
	public void testMissingSemicolon() {
		assertError(EvaluationMode.MIXED, "int a = 1; a\nname();",		"Expected ';'");
		assertError(EvaluationMode.MIXED, "int a = 1; a\nsetField(a);",	"Expected ';'");
	}

	/*
	 * Errors
	 */
	@Test
	public void testAllErrorsAreListed() {
		// the bodies are analysed even if the method is not called; the call of a method with an invalid signature is no further error
		String code = "int f(Unknown u) { return u.foo(); } int g() { return unknown; } int x = f(1); x.foo();";
		ParseException e = assertThrows(ParseException.class, () -> createParser(EvaluationMode.MIXED).evaluate(code, new TestClass()));
		List<Integer> starts = e.getErrors().stream().map(Diagnostic::getStart).collect(Collectors.toList());
		assertEquals(Arrays.asList(code.indexOf("Unknown"), code.indexOf("unknown"), code.lastIndexOf("foo")), starts, e.getErrors()::toString);
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testExceptionInMethod(EvaluationMode mode) {
		String code = "void f() { throw new IllegalStateException(\"x\"); } f();";
		EvaluationException e = assertThrows(EvaluationException.class, () -> createParser(mode).evaluate(code, new TestClass()));
		assertInstanceOf(IllegalStateException.class, e.getCause());
		assertEquals(code.indexOf("throw"), e.getPosition());
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testEndlessRecursion(EvaluationMode mode) throws ParseException {
		EvaluationException e = assertThrows(EvaluationException.class, () -> createParser(mode).evaluate("int f(int n) { return f(n + 1); } return f(0);", new TestClass()));
		assertInstanceOf(StackOverflowError.class, e.getCause());
		assertResult(mode, "caught",	"int f(int n) { return f(n + 1); } try { f(0); } catch (StackOverflowError e) { return \"caught\"; } return null;");
		CodeParser limitedParser = Parsers.createCodeParser(ParserSettingsBuilder.create().evaluationMode(mode).stepLimit(500).build());
		ExecutionAbortedException aborted = assertThrows(ExecutionAbortedException.class, () -> limitedParser.evaluate("int f(int n) { return f(n + 1); } return f(0);", null));
		assertEquals(AbortReason.STEP_LIMIT, aborted.getReason());
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testCompiledCode(EvaluationMode mode) throws ParseException {
		CompiledExpression compiled = createParser(mode).compile("int count = 0; int f(int x) { count += x; return count; } f(1); return f(field);", new TestClass());
		assertEquals(8, compiled.evaluate(new TestClass()));
		assertEquals(8, compiled.evaluate(new TestClass()));
	}

	/*
	 * Accesses
	 */
	@Test
	public void testAccesses() throws ParseException {
		List<Object> accesses = new ArrayList<>();
		CodeParser parser = Parsers.createCodeParser(ParserSettingsBuilder.create()
			.extension((grammar, resolver) -> resolver.accessListener(access -> accesses.add(access.getConstruct())))
			.build());
		String code = "int f() { return \"abc\".length(); } int notCalled() { return \"abc\".hashCode(); } return f();";
		List<Object> constructs = parser.getConstructs(code, null).getUses().stream().map(ConstructUse::getConstruct).collect(Collectors.toList());
		List<Object> expectedConstructs = Arrays.asList(getStringMethod("length"), getStringMethod("hashCode"));
		assertEquals(expectedConstructs, constructs);
		assertEquals(3, parser.evaluate(code, null));
		assertEquals(Collections.singletonList(getStringMethod("length")), accesses);
	}

	/*
	 * Code completion. The caret is at '^'.
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testCompletion(EvaluationMode mode) throws ParseException {
		assertFirstCompletion(mode, "twice()",		"int twice(int x) { return 2 * x; } int y = twi^");
		assertFirstCompletion(mode, "twice()",		"twi^; int twice(int x) { return 2 * x; }");
		assertFirstCompletion(mode, "twice()",		"int twice(int x) { return twi^");
		// parameters, local variables and script variables in a body
		assertFirstCompletion(mode, "parameter",	"int f(int parameter) { return par^; }");
		assertFirstCompletion(mode, "parameter",	"int f(int parameter) { return par^");
		assertFirstCompletion(mode, "local",		"int f() { int local = 1; if (true) { loc^ } return 1; } f();");
		assertFirstCompletion(mode, "script",		"int script = 1; int f() { return scr^; }");
		assertFirstCompletion(mode, "length()",		"String script = \"\"; int f() { return script.len^; }");
		assertFirstCompletion(mode, "length()",		"int f(String parameter) { return parameter.len^; }");
		assertFirstCompletion(mode, "length()",		"String f() { return \"a\"; } int x = f().len^");
		// also if the signature has an error
		assertFirstCompletion(mode, "parameter",	"int f(Unknown u, String parameter) { return par^; }");
		for (String code : new String[]{ "int f(Strin^ s) { return 1; }", "Strin^ f(int i) { return null; }", "int f() throws Strin^ { return 1; }" }) {
			assertTrue(getCompletions(mode, code).stream().anyMatch(completion -> completion.getTextToInsert().equals("String")), code);
		}
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testCompletionResult(EvaluationMode mode) throws ParseException {
		List<CodeCompletion> completions = getCompletions(mode, "int name(int x, String... s) { return 1; } int later = 1; nam^").stream()
			.filter(completion -> completion.getTextToInsert().equals("name()"))
			.collect(Collectors.toList());
		// the method of "this" is hidden
		assertEquals(1, completions.size());
		CodeCompletion completion = completions.get(0);
		assertEquals("name(int, String...)", completion.toString());
		assertEquals(CodeCompletionType.METHOD, completion.getType());
		assertEquals(completion.getInsertionBegin() + "name(".length(), completion.getCaretPositionAfterInsertion());

		List<String> texts = getCompletions(mode, "int before = 1; int f() { return b^; } int after = 1;").stream().map(CodeCompletion::getTextToInsert).collect(Collectors.toList());
		assertTrue(texts.contains("before"));
		assertFalse(texts.contains("after"));
		assertEquals(Collections.emptyList(), getCompletions(mode, "int f() { return ^; }"));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testCompletionMethod(EvaluationMode mode) throws ParseException {
		CodeCompletionMethod completion = getMethodCompletion(mode, "int name(int x, String... s) { return 1; } nam^");
		GeneralizedExecutable method = completion.getMethod();
		assertNull(method.getWrappedExecutable());
		assertEquals("name", method.getName());
		assertArrayEquals(new Class<?>[]{ int.class, String[].class }, method.getParameterTypes());
		assertTrue(method.isVarArgs());
		assertEquals(int.class, method.getReturnType());
		assertFalse(method.isInstanceMethod());

		// completions of different runs are equal if the signatures are
		assertEquals(completion, getMethodCompletion(mode, "int name(int x, String... s) { return 2; } nam^"));
		assertNotEquals(completion, getMethodCompletion(mode, "int name(int x, String[] s) { return 1; } nam^"));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testArgumentInfo(EvaluationMode mode) throws ParseException {
		String overloads = "int f(int x) { return 1; } int f(String s, int... x) { return 1; } int f() { return 1; } ";
		assertArgumentInfo(mode, overloads + "f(^)",				0, "f(int)", true,	"f(String, int...)", true,	"f()", true);
		assertArgumentInfo(mode, overloads + "f(^1)",				0, "f(int)", true,	"f(String, int...)", true,	"f()", true);
		assertArgumentInfo(mode, overloads + "f(\"a\", ^1)",		1, "f(int)", false,	"f(String, int...)", true,	"f()", false);
		assertArgumentInfo(mode, overloads + "f(\"a\", 1, ^2)",	2, "f(int)", false,	"f(String, int...)", true,	"f()", false);
		// before the declaration and in a body
		assertArgumentInfo(mode, "f(^1); int f(int x) { return 1; }",	0, "f(int)", true);
		assertArgumentInfo(mode, "int f(int x) { return f(^1); }",		0, "f(int)", true);
		// calls of methods of classes in and around calls of script methods
		String declaration = "int f(int x) { return 1; } ";
		assertArgumentInfo(mode, declaration + "f(setField(^1))",		0, "setField(int)", true);
		assertArgumentInfo(mode, declaration + "setField(f(^1))",		0, "f(int)", true);
		// an error in the signature is reported
		assertThrows(SemanticException.class, () -> getArgumentInfo(mode, "int f(Unknown x) { return 1; } f(^1)"));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testArgumentInfoOfClassMethod(EvaluationMode mode) throws Exception {
		Map<GeneralizedExecutable, Boolean> overloads = getArgumentInfo(mode, "Math.abs(^1L)").get().getApplicableExecutableOverloads();
		assertEquals(4, overloads.size());
		Method abs = Math.class.getMethod("abs", long.class);
		assertEquals(true, overloads.get(GeneralizedExecutable.of(abs)));
		assertTrue(overloads.keySet().stream().anyMatch(executable -> abs.equals(executable.getWrappedExecutable())));
		assertTrue(createExpressionParser(mode).getExecutableArgumentInfo("1 + Math.abs(1)", 13, new TestClass()).isPresent());
	}

	/*
	 * Helpers
	 */
	private static Object getStringMethod(String name) {
		try {
			return String.class.getMethod(name);
		} catch (NoSuchMethodException e) {
			throw new IllegalStateException(e);
		}
	}

	private static void assertResult(EvaluationMode mode, Object expectedResult, String code) throws ParseException {
		assertEquals(expectedResult, createParser(mode).evaluate(code, new TestClass()), code);
	}

	private static void assertError(EvaluationMode mode, String code, String expectedMessage) {
		ParseException e = assertThrows(ParseException.class, () -> createParser(mode).evaluate(code, new TestClass()), code);
		assertTrue(e.getMessage().contains(expectedMessage), code + ": " + e.getMessage());
	}

	private static void assertFirstCompletion(EvaluationMode mode, String expectedText, String codeWithCaret) throws ParseException {
		List<String> texts = getCompletions(mode, codeWithCaret).stream().map(CodeCompletion::getTextToInsert).collect(Collectors.toList());
		assertFalse(texts.isEmpty(), codeWithCaret);
		assertEquals(expectedText, texts.get(0), codeWithCaret);
	}

	private static List<CodeCompletion> getCompletions(EvaluationMode mode, String codeWithCaret) throws ParseException {
		int caretPosition = codeWithCaret.indexOf('^');
		List<CodeCompletion> completions = new ArrayList<>(createParser(mode).getCompletions(codeWithCaret.replace("^", ""), caretPosition, new TestClass()));
		completions.sort(Parsers.COMPLETION_COMPARATOR);
		return ImmutableList.copyOf(completions);
	}

	private static CodeCompletionMethod getMethodCompletion(EvaluationMode mode, String codeWithCaret) throws ParseException {
		return (CodeCompletionMethod) getCompletions(mode, codeWithCaret).get(0);
	}

	private static Optional<ExecutableArgumentInfo> getArgumentInfo(EvaluationMode mode, String codeWithCaret) throws ParseException {
		return createParser(mode).getExecutableArgumentInfo(codeWithCaret.replace("^", ""), codeWithCaret.indexOf('^'), new TestClass());
	}

	/**
	 * @param expectedOverloads		signatures, each followed by whether the overload is applicable
	 */
	private static void assertArgumentInfo(EvaluationMode mode, String codeWithCaret, int expectedArgumentIndex, Object... expectedOverloads) throws ParseException {
		Optional<ExecutableArgumentInfo> info = getArgumentInfo(mode, codeWithCaret);
		assertTrue(info.isPresent(), codeWithCaret);
		assertEquals(expectedArgumentIndex, info.get().getCurrentArgumentIndex(), codeWithCaret);
		List<Object> overloads = new ArrayList<>();
		info.get().getApplicableExecutableOverloads().forEach((executable, applicable) -> {
			overloads.add(executable.toString());
			overloads.add(applicable);
		});
		assertEquals(Arrays.asList(expectedOverloads), overloads, codeWithCaret);
	}

	private static CodeParser createParser(EvaluationMode mode) {
		return Parsers.createCodeParser(ParserSettingsBuilder.create().evaluationMode(mode).build());
	}

	private static ExpressionParser createExpressionParser(EvaluationMode mode) {
		return Parsers.createExpressionParser(ParserSettingsBuilder.create().evaluationMode(mode).build());
	}

	private static CodeParser createParser(EvaluationMode mode, Variables variables) {
		return Parsers.createExpressionParserBuilder(ParserSettingsBuilder.create().evaluationMode(mode).build()).variables(variables).createCodeParser();
	}

	public static class TestClass
	{
		public int	field	= 7;

		public String name() {
			return "this";
		}

		public int setField(int value) {
			field = value;
			return value;
		}
	}
}
