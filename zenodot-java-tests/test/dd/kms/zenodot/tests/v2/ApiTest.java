package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.CompiledExpression;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.LambdaExecutionException;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.Point;
import java.lang.reflect.Method;
import java.time.Duration;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The API as a host uses it: compiled texts with variables per evaluation, error positions, texts without result, lambdas
 * that outlive their run, and invalid settings
 */
public class ApiTest
{
	/*
	 * Variables per evaluation
	 */
	@Test
	public void testVariablesPerEvaluation() throws ParseException {
		Variables variables = createVariables(1);
		CompiledExpression compiled = Parsers.createParserBuilder(ParserSettingsBuilder.create().build()).variables(variables).createExpressionParser().compile("x += 10");
		Variables otherVariables = createVariables(2);
		assertEquals(12, compiled.evaluate(null, otherVariables));
		assertEquals(12, otherVariables.getValue("x"));
		assertEquals(1, variables.getValue("x"));
		assertEquals(11, compiled.evaluate());
	}

	@Test
	public void testVariablesInParallel() throws ParseException {
		CompiledExpression compiled = Parsers.createParserBuilder(ParserSettingsBuilder.create().build()).variables(createVariables(0)).createCodeParser()
			.compile("int start = x; for (int i = 0; i < 100; i++) { x++; } return x - start;");
		List<Object> results = IntStream.range(0, 200).parallel().mapToObj(i -> {
			try {
				return compiled.evaluate(null, createVariables(i));
			} catch (ParseException e) {
				return e;
			}
		}).distinct().collect(Collectors.toList());
		assertEquals(100, results.get(0));
		assertEquals(1, results.size());
	}

	@Test
	public void testOtherDeclarations() throws ParseException {
		CompiledExpression compiled = Parsers.createParserBuilder(ParserSettingsBuilder.create().build()).variables(createVariables(1)).createExpressionParser().compile("x");
		assertThrows(IllegalArgumentException.class, () -> compiled.evaluate(null, Variables.create()));
		assertThrows(IllegalArgumentException.class, () -> compiled.evaluate(null, Variables.create().createVariable("x", "a", false)));
		assertThrows(IllegalArgumentException.class, () -> compiled.evaluate(null, Variables.create().createVariable("x", int.class, 1, true)));
	}

	/**
	 * A variable that did not exist when the text was compiled must not change its meaning
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testAdditionalVariables(EvaluationMode mode) throws ParseException {
		Variables variables = createVariables(1);
		ExpressionParser parser = Parsers.createParserBuilder(ParserSettingsBuilder.create().evaluationMode(mode).build()).variables(variables).createExpressionParser();
		Point point = new Point(10, 20);
		CompiledExpression compiled = parser.compile("x + y", point);
		assertEquals(21, compiled.evaluate(point));
		variables.createVariable("y", 500, false);
		assertEquals(21, compiled.evaluate(point));
		assertEquals(22, compiled.evaluate(point, createVariables(2).createVariable("y", "a", true)));
		// a text that is compiled now knows it
		assertEquals(501, parser.compile("x + y", point).evaluate(point));
	}

	private static Variables createVariables(int x) {
		return Variables.create().createVariable("x", int.class, x, false);
	}

	/*
	 * Error positions
	 */
	@Test
	public void testLineAndColumn() {
		CodeParser parser = Parsers.createCodeParser(ParserSettingsBuilder.create().build());
		ParseException e = assertThrows(ParseException.class, () -> parser.evaluate("int i = 1;\n\treturn unknown;"));
		assertEquals(2, e.getTextPosition().getLine());
		assertEquals(9, e.getTextPosition().getColumn());
		assertTrue(e.getMessage().startsWith("Parse exception at position 19 (line 2, column 9): "), e.getMessage());
	}

	/*
	 * Texts without result
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testVoidExpression(EvaluationMode evaluationMode) throws ParseException {
		ExpressionParser parser = Parsers.createExpressionParser(ParserSettingsBuilder.create().evaluationMode(evaluationMode).build());
		Device device = new Device();
		assertNull(parser.evaluate("setValue(3)", device));
		assertEquals(3, device.value);
		CompiledExpression compiled = parser.compile("setValue(4)", device);
		assertNull(compiled.evaluate(device));
		assertEquals(4, device.value);
		if (evaluationMode != EvaluationMode.DYNAMIC_TYPING) {
			assertEquals(void.class, compiled.getResultType());
		}
		// a part of an expression still needs a value
		assertThrows(ParseException.class, () -> parser.evaluate("1 + setValue(5)", device));
		assertThrows(ParseException.class, () -> parser.evaluate("String.valueOf(setValue(5))", device));
		if (evaluationMode != EvaluationMode.DYNAMIC_TYPING) {
			// without an analysis, the call is only known to have no value after it has been executed
			assertEquals(4, device.value);
		}
	}

	/*
	 * Lambdas after their run
	 */
	@ParameterizedTest
	@ValueSource(strings = { "() -> getValue()", "this::getValue" })
	public void testDeniedAccessAfterRun(String lambda) throws ParseException {
		boolean[] deny = { false };
		SecurityException denial = new SecurityException("denied");
		ParserSettings settings = ParserSettingsBuilder.create().importPackages("java.util.function").accessListener(access -> {
			if (deny[0] && access.getConstruct().toString().contains("getValue")) {
				throw denial;
			}
		}).build();
		Supplier<?> supplier = (Supplier<?>) Parsers.createCodeParser(settings).evaluate("Supplier<Integer> s = " + lambda + "; return s;", new Device());
		assertEquals(0, supplier.get());
		deny[0] = true;
		LambdaExecutionException e = assertThrows(LambdaExecutionException.class, supplier::get);
		assertInstanceOf(EvaluationException.class, e.getParseException());
		assertSame(denial, e.getParseException().getCause());
	}

	/**
	 * An exception of the called code reaches the caller unchanged
	 */
	@ParameterizedTest
	@ValueSource(strings = { "() -> fail()", "this::fail" })
	public void testExceptionAfterRun(String lambda) throws ParseException {
		ParserSettings settings = ParserSettingsBuilder.create().importPackages("java.util.function").build();
		Supplier<?> supplier = (Supplier<?>) Parsers.createCodeParser(settings).evaluate("Supplier<Integer> s = " + lambda + "; return s;", new Device());
		assertEquals("failed", assertThrows(IllegalStateException.class, supplier::get).getMessage());
	}

	/**
	 * The inner lambda belongs to the call of the outer one, so the script cannot catch the denied access. A later call is not
	 * affected.
	 */
	@Test
	public void testDeniedAccessInNestedLambdaAfterRun() throws ParseException {
		ParserSettings settings = ParserSettingsBuilder.create().importPackages("java.util", "java.util.function").accessListener(access -> {
			if (access.getConstruct() instanceof Method && ((Method) access.getConstruct()).getName().equals("gc")) {
				throw new SecurityException("denied");
			}
		}).build();
		Function<Boolean, Object> function = (Function<Boolean, Object>) Parsers.createCodeParser(settings).evaluate("Runnable inner = () -> System.gc(); Function<Boolean, Object> f = b -> {"
			+ " try { if (b) { inner.run(); } } catch (Throwable t) { }"
			+ " return \"ok\"; }; return f;", null);
		assertEquals("ok", function.apply(false));
		assertThrows(LambdaExecutionException.class, () -> function.apply(true));
		assertEquals("ok", function.apply(false));
	}

	/*
	 * Settings
	 */
	@Test
	public void testInvalidSettings() {
		ParserSettingsBuilder builder = ParserSettingsBuilder.create();
		assertThrows(IllegalArgumentException.class, () -> builder.timeout(Duration.ofSeconds(-1)));
		assertThrows(IllegalArgumentException.class, () -> builder.timeout(Duration.ZERO));
		assertThrows(IllegalArgumentException.class, () -> builder.importPackages("java.util.*"));
		assertThrows(IllegalArgumentException.class, () -> builder.importPackages(""));
		assertThrows(IllegalArgumentException.class, () -> builder.importClasses(int.class));
		assertThrows(IllegalArgumentException.class, () -> builder.tag("java.util.List", "tag"));
		assertThrows(IllegalArgumentException.class, () -> builder.tag(List.class));
		assertThrows(NullPointerException.class, () -> builder.evaluationMode(null));
		assertThrows(NullPointerException.class, () -> builder.accessListener(null));
	}

	public static class Device
	{
		private int	value;

		public int getValue() {
			return value;
		}

		public void setValue(int value) {
			this.value = value;
		}

		public int fail() {
			throw new IllegalStateException("failed");
		}
	}
}
