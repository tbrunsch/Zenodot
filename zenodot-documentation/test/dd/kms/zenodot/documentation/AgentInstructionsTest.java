package dd.kms.zenodot.documentation;

import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The statements of {@code docs/AgentInstructions.md}. If one of these tests fails, the instructions have to be changed as well.
 */
public class AgentInstructionsTest
{
	private final CodeParser	parser	= Parsers.createCodeParser(ParserSettingsBuilder.create().importPackages(Arrays.asList("java.util", "java.util.function")).build());

	@Test
	public void testAllowed() throws Exception {
		Object result = parser.evaluate(String.join("\n",
			"import java.util.stream.Collectors;",
			"int limit = 2;",
			"boolean isLong(String word) {",
			"    return word.length() > limit;",
			"}",
			"Map<String, Integer> lengths = new TreeMap<>();",
			"for (String word : Arrays.asList(\"a\", \"abc\", \"abcd\")) {",
			"    if (isLong(word)) { lengths.put(word, word.length()); }",
			"}",
			"Function<Integer, Integer> twice = i -> 2 * i;",
			"return lengths.values().stream().map(twice).collect(Collectors.toList());"));
		assertEquals(Arrays.asList(6, 8), result);
	}

	/**
	 * The rest of a script that has been cut off between two statements is valid
	 */
	@Test
	public void testCutOffScript() throws Exception {
		String script = "List<Integer> values = new ArrayList<>(); values.add(1); return values;";
		assertEquals(Arrays.asList(1), parser.evaluate(script));
		assertNull(parser.evaluate(script.substring(0, script.indexOf("return"))));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"class A { int i; }                                             | Class declarations are not supported",
		"interface A { int get(); }                                     | Interface declarations are not supported",
		"enum A { B, C }                                                | Enum declarations are not supported",
		"Runnable r = new Runnable() { public void run() {} };          | Anonymous classes are not supported",
		"<T> T first(List<T> list) { return list.get(0); }              | Use concrete types or Object",
		"outer: for (int i = 0; i < 3; i++) { continue outer; }         | Cannot resolve symbol",
		"int i = 0; import java.io.File;                                | Imports must be at the start of the script"
	})
	public void testNotAllowed(String script, String expectedMessage) {
		ParseException e = assertThrows(ParseException.class, () -> parser.evaluate("int n = 0;\n" + script));
		assertTrue(e.getMessage().contains(expectedMessage), e.getMessage());
		assertTrue(e.getMessage().contains("line 2"), e.getMessage());
	}
}
