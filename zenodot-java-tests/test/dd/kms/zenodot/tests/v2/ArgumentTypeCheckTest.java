package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Arguments must fit the types of the parameters that follow from type arguments. javac 17 accepts and rejects the same calls.
 */
public class ArgumentTypeCheckTest
{
	/**
	 * The {@code #} marks the reported argument
	 */
	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"List<String> l = new ArrayList<>(); l.add(#1);							| java.lang.String	| int",
		"List<Double> l = new ArrayList<>(); l.add(#1);							| java.lang.Double	| int",
		"List<String> l = new ArrayList<>(); Object o = 1; l.add(#o);			| java.lang.String	| java.lang.Object",
		"Map<String, Integer> m = new HashMap<>(); m.put(\"a\", #\"b\");		| java.lang.Integer	| java.lang.String",
		"Arrays.<String>asList(#1, 2);											| java.lang.String	| int",
		"Arrays.<Integer>asList(1, #2.5);										| java.lang.Integer	| double",
		"Collections.<String>singletonList(#1);									| java.lang.String	| int",
		"new ArrayList<String>().add(#1);										| java.lang.String	| int",
		"Box<Integer> b = null; b.set(#1.5);										| java.lang.Integer	| double"
	})
	public void testWrongArguments(String markedCode, String expectedType, String foundType) {
		String code = markedCode.replace("#", "");
		for (EvaluationMode mode : EvaluationMode.values()) {
			SemanticException e = assertThrows(SemanticException.class, () -> createParser(mode).evaluate(code, null), code);
			assertEquals(markedCode.indexOf('#'), e.getPosition(), code);
			assertTrue(e.getMessage().contains("Expected an argument of type '" + expectedType + "', but found '" + foundType + "'"), e.getMessage());
		}
	}

	@Test
	public void testValidArguments() throws ParseException {
		assertResult("[1, null]",	"List<Integer> l = new ArrayList<>(); l.add(1); l.add(null); return l;");
		assertResult("[1, a]",		"List<Object> l = new ArrayList<>(); l.add(1); l.add(\"a\"); return l;");
		assertResult("[1, 2.5]",	"List<Number> l = new ArrayList<>(); l.add(1); l.add(2.5); return l;");
		assertResult("[1, 2]",		"return Arrays.<Number>asList(1, 2);");
		assertResult("[a]",			"return Arrays.<String>asList(new String[]{ \"a\" });");
		assertResult("[1]",			"List<? super Integer> l = new ArrayList<>(); l.add(1); return l;");
		assertResult("[1]",			"var l = new ArrayList<>(); l.add(1); return l;");
		assertResult("[1, a]",		"List l = new ArrayList(); l.add(1); l.add(\"a\"); return l;");
		assertResult("false",		"List<String> l = new ArrayList<>(); return l.contains(1);");
		assertResult("[]",			"List<Integer> l = new ArrayList<>(Arrays.asList(1)); l.remove(0); return l;");
		assertResult("{a=[1]}",		"Map<String, List<Integer>> m = new HashMap<>(); m.computeIfAbsent(\"a\", k -> new ArrayList<>()).add(1); return m;");
		// the arguments determine the type
		assertResult("[1, a]",		"return Arrays.asList(1, \"a\");");
		assertResult("[1.5, 1]",	"return Arrays.asList(1.5, 1);");
	}

	/**
	 * An overload that the type arguments exclude does not hide another one
	 */
	@Test
	public void testOverloads() throws ParseException {
		assertResult("number",	"return new Overloads<Integer>().set(1);");
		assertResult("object",	"return new Overloads<Integer>().set(1.5);");
	}

	private static void assertResult(String expectedResult, String code) throws ParseException {
		for (EvaluationMode mode : EvaluationMode.values()) {
			assertEquals(expectedResult, String.valueOf(createParser(mode).evaluate(code, null)), mode + ": " + code);
		}
	}

	private static CodeParser createParser(EvaluationMode mode) {
		return Parsers.createCodeParser(ParserSettingsBuilder.create().importPackages("java.util").importClasses(Box.class, Overloads.class).evaluationMode(mode).build());
	}

	public static class Box<T>
	{
		private final List<T>	values	= new ArrayList<>();

		public void set(T value) {
			values.add(value);
		}
	}

	public static class Overloads<T extends Number>
	{
		public String set(T value) {
			return "number";
		}

		public String set(Object value) {
			return "object";
		}
	}
}
