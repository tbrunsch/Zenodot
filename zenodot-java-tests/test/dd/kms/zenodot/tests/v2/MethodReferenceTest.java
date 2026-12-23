package dd.kms.zenodot.tests.v2;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.common.AccessModifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Method references, which Zenodot 1 did not support. See the concept, section "Method references".
 */
public class MethodReferenceTest
{
	private static final String	TAG	= "deletion";

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testForms(EvaluationMode mode) throws ParseException {
		CodeParser parser = createParser();
		ExpressionParser expressionParser = createExpressionParser(mode);
		TestClass testInstance = new TestClass();
		// static method
		assertEquals("1,2,3",				expressionParser.evaluate("Stream.of(1, 2, 3).map(String::valueOf).collect(Collectors.joining(\",\"))", testInstance));
		// unbound instance method: the receiver is an Object due to erasure (lenient matching)
		assertEquals(Arrays.asList(1, 2, 3),	expressionParser.evaluate("names.stream().map(String::length).collect(Collectors.toList())", testInstance));
		// bound instance methods
		assertEquals(Arrays.asList("a", "bb", "ccc"),	parser.evaluate("List<String> result = new ArrayList<>(); names.forEach(result::add); return result;", testInstance));
		assertEquals("aabbbbcccccc",		expressionParser.evaluate("names.stream().map(this::twice).collect(Collectors.joining())", testInstance));
		// constructors
		assertEquals(new ArrayList<>(),		expressionParser.evaluate("((Supplier) ArrayList::new).get()", testInstance));
		assertArrayEquals(new String[]{ "a", "bb", "ccc" }, (Object[]) expressionParser.evaluate("names.stream().toArray(String[]::new)", testInstance));
		assertArrayEquals(new int[3],		(int[]) expressionParser.evaluate("((IntFunction) int[]::new).apply(3)", testInstance));
		// declaration, assignment and cast
		assertEquals(3,						parser.evaluate("Function f = String::length; return f.apply(\"abc\");", testInstance));
		assertEquals(4,						parser.evaluate("Function f = null; f = String::length; return f.apply(\"abcd\");", testInstance));
		assertEquals(5,						expressionParser.evaluate("((ToIntFunction) String::length).applyAsInt(\"abcde\")", testInstance));
		// as result of a lambda body
		assertEquals(2,						expressionParser.evaluate("applyFactory(() -> String::length, \"ab\")", testInstance));
		// the same for a lambda; before method references, the body of a lambda was executed without its target type
		assertEquals(3,						expressionParser.evaluate("applyFactory(() -> (String s) -> s.length(), \"abc\")", testInstance));
		// as result of a return statement in the block body of a lambda
		assertEquals(4,						expressionParser.evaluate("applyFactory(() -> { return String::length; }, \"abcd\")", testInstance));
		assertEquals(5,						expressionParser.evaluate("applyFactory(() -> { if (true) { return (String s) -> s.length(); } return null; }, \"abcde\")", testInstance));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testOverloadOfEnclosingCall(EvaluationMode mode) throws ParseException {
		ExpressionParser parser = createExpressionParser(mode);
		TestClass testInstance = new TestClass();
		// a method that returns a value prefers Callable over Runnable, like in Java
		assertEquals("Callable",	parser.evaluate("run(this::task)", testInstance));
		assertEquals("Runnable",	parser.evaluate("run(this::doNothing)", testInstance));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testSelectionTime(EvaluationMode mode) throws ParseException {
		ExpressionParser parser = createExpressionParser(mode);
		TestClass testInstance = new TestClass();
		// the elements are known to be Strings
		assertEquals("abbccc", parser.evaluate("names.stream().map(StringBuilder::new).map(Object::toString).collect(Collectors.joining())", testInstance));
		/*
		 * If the type of the elements is unknown, StringBuilder(String), StringBuilder(CharSequence) and
		 * StringBuilder(int) all accept an Object that is cast. Static and mixed typing select once and find this
		 * ambiguous; dynamic typing selects by the runtime class String.
		 */
		String expression = "((java.util.List) names).stream().map(StringBuilder::new).map(Object::toString).collect(Collectors.joining())";
		// the body of a lambda is analysed without values, also under dynamic typing
		String lambdaExpression = "((Supplier) () -> " + expression + ").get()";
		if (mode == EvaluationMode.DYNAMIC_TYPING) {
			assertEquals("abbccc", parser.evaluate(expression, testInstance));
			assertEquals("abbccc", parser.evaluate(lambdaExpression, testInstance));
		} else {
			assertAmbiguous(() -> parser.evaluate(expression, testInstance));
			assertAmbiguous(() -> parser.evaluate(lambdaExpression, testInstance));
		}
		// code has static typing, also if the settings select dynamic typing
		CodeParser codeParser = Parsers.createCodeParser(createSettings(mode).build());
		assertAmbiguous(() -> codeParser.evaluate("return " + expression + ";", testInstance));
		// Integer::toString is ambiguous in Java (static toString(int) and toString()), in all modes here
		assertThrows(SemanticException.class, () -> parser.evaluate("((Function) Integer::toString).apply(5)", testInstance));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testLambdaExpressionParser(EvaluationMode mode) throws ParseException {
		ParserSettings settings = createSettings(mode).build();
		Function<String, Integer> length = Parsers.createExpressionParserBuilder(settings).createLambdaParser(Function.class).evaluate("String::length", null);
		assertEquals(4, length.apply("abcd"));
		ToIntFunction<String> length2 = Parsers.createExpressionParserBuilder(settings).createLambdaParser(ToIntFunction.class).compileForType("String::length", Object.class).evaluate(null);
		assertEquals(2, length2.applyAsInt("ab"));
		// with declared parameter types, String::format matches strictly (varargs)
		BiFunction<String, Object, String> format = Parsers.createExpressionParserBuilder(settings).createLambdaParser(BiFunction.class, String.class, Object.class).evaluate("String::format", null);
		assertEquals("<1>", format.apply("<%s>", 1));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testErrors(EvaluationMode mode) {
		CodeParser parser = createParser();
		ExpressionParser expressionParser = createExpressionParser(mode);
		TestClass testInstance = new TestClass();
		SemanticException noTarget = assertThrows(SemanticException.class, () -> expressionParser.evaluate("String::length", testInstance));
		assertTrue(noTarget.getMessage().contains("functional interface"), noTarget.getMessage());
		assertThrows(SemanticException.class, () -> parser.evaluate("Object o = String::length; return o;", testInstance));
		assertThrows(SemanticException.class, () -> expressionParser.evaluate("((Supplier) String::unknownMethod).get()", testInstance));
		assertThrows(SemanticException.class, () -> expressionParser.evaluate("((Runnable) List::new)", testInstance));
		// the receiver of a bound method reference is checked when the reference is created; mixed typing knows the value during the analysis
		Class<? extends ParseException> expectedClass = mode == EvaluationMode.MIXED ? SemanticException.class : EvaluationException.class;
		ExpressionParser parserWithVariable = Parsers.createExpressionParserBuilder(createSettings(mode).build())
			.variables(Variables.create().createVariable("s", String.class, null, true))
			.createExpressionParser();
		assertThrows(expectedClass, () -> parserWithVariable.evaluate("(Supplier) s::length", testInstance));
		// code has static typing
		assertThrows(EvaluationException.class, () -> parser.evaluate("String s = null; Supplier sup = s::length; return 1;", testInstance));
	}

	@Test
	public void testCompletion() throws ParseException {
		assertEquals("valueOf",	getFirstCompletion("Stream.of(1).map(String::valueO"));
		assertEquals("print",	getFirstCompletion("names.forEach(System.out::print"));
		assertEquals("new",		getFirstCompletion("Supplier s = ArrayList::ne"));
		// methods that match the functional interface are rated higher: length() and hashCode() return an int
		assertTrue(ImmutableSet.of("length", "hashCode").contains(getFirstCompletion("ToIntFunction f = String::")));
	}

	@Test
	public void testTags() throws Exception {
		Method delete = TestClass.class.getDeclaredMethod("delete", String.class);
		List<Object> accessedArguments = new ArrayList<>();
		CodeParser parser = Parsers.createCodeParser(createSettings(EvaluationMode.STATIC_TYPING)
			.extension((grammar, resolver) -> resolver
				.tag(delete, TAG)
				.accessListener(access -> {
					if (access.getTags().contains(TAG)) {
						accessedArguments.add(access.getArguments().get(0));
					}
				}))
			.build());
		TestClass testInstance = new TestClass();
		String code = "names.forEach(this::delete);";
		List<ConstructUse> taggedConstructs = parser.getConstructs(code, testInstance).getUses().stream()
			.filter(use -> !use.getTags().isEmpty())
			.collect(Collectors.toList());
		assertEquals(1, taggedConstructs.size());
		ConstructUse taggedConstruct = taggedConstructs.get(0);
		assertEquals(delete, taggedConstruct.getConstruct());
		assertEquals("delete", code.substring(taggedConstruct.getStart(), taggedConstruct.getEnd()));
		// the listener is called on each invocation through the reference
		parser.evaluate(code, testInstance);
		assertEquals(Arrays.asList("a", "bb", "ccc"), accessedArguments);
		assertEquals(Arrays.asList("a", "bb", "ccc"), testInstance.deleted);
	}

	@Test
	public void testListenerCanBlockInvocation() throws Exception {
		Method delete = TestClass.class.getDeclaredMethod("delete", String.class);
		CodeParser parser = Parsers.createCodeParser(createSettings(EvaluationMode.STATIC_TYPING)
			.extension((grammar, resolver) -> resolver
				.tag(delete, TAG)
				.accessListener(access -> {
					if (access.getTags().contains(TAG)) {
						throw new SecurityException("blocked");
					}
				}))
			.build());
		TestClass testInstance = new TestClass();
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate("names.forEach(this::delete);", testInstance));
		assertTrue(e.getCause() instanceof SecurityException, String.valueOf(e.getCause()));
		// the blocked access is called by Java code (forEach), but the script must not be able to catch it
		assertThrows(EvaluationException.class, () -> parser.evaluate("try { names.forEach(this::delete); } catch (Exception ex) {} return 1;", testInstance));
		assertEquals(ImmutableList.of(), testInstance.deleted);
	}

	private static void assertAmbiguous(Executable evaluation) {
		SemanticException e = assertThrows(SemanticException.class, evaluation);
		assertTrue(e.getMessage().contains("Ambiguous method reference"), e.getMessage());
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
			.importPackages(Arrays.asList("java.util", "java.util.function", "java.util.stream", "java.util.concurrent"))
			.minimumFieldAccessModifier(AccessModifier.PACKAGE_PRIVATE)
			.minimumMethodAccessModifier(AccessModifier.PACKAGE_PRIVATE);
	}

	static class TestClass
	{
		final List<String>	names	= Arrays.asList("a", "bb", "ccc");
		final List<String>	deleted	= new ArrayList<>();

		String twice(String s) {
			return s + s;
		}

		String task() {
			return "x";
		}

		void doNothing() {}

		void delete(String name) {
			deleted.add(name);
		}

		String run(Runnable runnable) {
			return "Runnable";
		}

		String run(Callable<String> callable) {
			return "Callable";
		}

		int applyFactory(LengthFactory factory, String s) {
			return factory.create().applyAsInt(s);
		}
	}

	interface LengthFactory
	{
		ToIntFunction<String> create();
	}
}
