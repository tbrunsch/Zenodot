package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.CompiledExpression;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Arrays;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Dynamic typing uses the types of the values, also where the values are only known at runtime: in compiled expressions and in the
 * bodies of lambdas
 */
public class DynamicTypingTest
{
	/**
	 * If only the type of {@code this} is known, then the operand types are left to the execution
	 */
	@ParameterizedTest
	@CsvSource(delimiter = '#', value = {
		"number++#								1",
		"--number#								0",
		"flag && true#							true",
		"true && flag#							true",
		"flag || false#							true",
		"get(() -> { for (var x : list) { return x; } return null; })#		a",
		"get(() -> { for (String x : strings) { return x; } return null; })#	b",
		"get(() -> { try { throw exception; } catch (IllegalStateException e) { return \"caught\"; } })#	caught"
	})
	public void testCompileForType(String expression, String expectedResult) throws ParseException {
		CompiledExpression compiledExpression = createParser(EvaluationMode.DYNAMIC_TYPING).compileForType(expression, TestClass.class);
		assertEquals(expectedResult, String.valueOf(compiledExpression.evaluate(new TestClass())));
	}

	@Test
	public void testCompiledOperatorFails() throws ParseException {
		CompiledExpression compiledExpression = createParser(EvaluationMode.DYNAMIC_TYPING).compileForType("text++", TestClass.class);
		assertThrows(ParseException.class, () -> compiledExpression.evaluate(new TestClass()));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '#', value = {
		"get(() -> text.length())#						3",
		"get(() -> { return text.length(); })#			3",
		"apply(x -> x.length())#						2",
		"apply(x -> get(() -> x.length()))#				2",
		"apply(x -> x.length() + text.length())#		5",
		"list.stream().map(x -> x.length()).count()#	1"
	})
	public void testLambdaBody(String expression, String expectedResult) throws ParseException {
		ExpressionParser parser = createParser(EvaluationMode.DYNAMIC_TYPING);
		assertEquals(expectedResult, String.valueOf(parser.evaluate(expression, new TestClass())));
		assertEquals(expectedResult, String.valueOf(parser.compile(expression, new TestClass()).evaluate(new TestClass())));
		assertEquals(expectedResult, String.valueOf(parser.compileForType(expression, TestClass.class).evaluate(new TestClass())));
	}

	/**
	 * A member that does not exist is only reported when the lambda is called
	 */
	@Test
	public void testUnknownMemberInLambdaBody() throws ParseException {
		ExpressionParser parser = createParser(EvaluationMode.DYNAMIC_TYPING);
		assertEquals("ignored", parser.evaluate("ignore(() -> text.unknown())", new TestClass()));
		assertThrows(SemanticException.class, () -> parser.evaluate("get(() -> text.unknown())", new TestClass()));
	}

	@ParameterizedTest
	@EnumSource(value = EvaluationMode.class, names = "DYNAMIC_TYPING", mode = EnumSource.Mode.EXCLUDE)
	public void testOtherModesCheckLambdaBody(EvaluationMode mode) {
		assertThrows(SemanticException.class, () -> createParser(mode).evaluate("ignore(() -> text.length())", new TestClass()));
	}

	private static ExpressionParser createParser(EvaluationMode mode) {
		return Parsers.createExpressionParser(ParserSettingsBuilder.create().evaluationMode(mode).build());
	}

	public static class TestClass
	{
		public Object	number		= 1;
		public Object	flag		= true;
		public Object	text		= "abc";
		public Object	list		= Arrays.asList("a");
		public Object	strings		= Arrays.asList("b");
		public Object	exception	= new IllegalStateException();

		public Object get(Supplier<Object> supplier) {
			return supplier.get();
		}

		public Object apply(Function<Object, Object> function) {
			return function.apply("ab");
		}

		public String ignore(Supplier<Object> supplier) {
			return "ignored";
		}
	}
}
