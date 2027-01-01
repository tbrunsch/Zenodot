package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.access.Access;
import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.core.access.TagAssignment;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.api.tags.ClassMembers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What an application can tell the user about an access (the expression with the object and the arguments), and the developer (where the tags come from)
 */
public class AccessDescriptionTest
{
	/**
	 * Each line contains a script and the expressions of its accesses. The report and the listener return the same.
	 */
	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"file.delete();                                     | file.delete()",
		"java.io.File f = new java.io.File(\"a\", \"b\");   | new java.io.File(\"a\", \"b\")",
		"new java.io.File(\"a\").getName().length();        | new java.io.File(\"a\"); new java.io.File(\"a\").getName(); new java.io.File(\"a\").getName().length()",
		"list.forEach(String::length);                      | list.forEach(String::length); String::length",
		"list.forEach(s -> s.length());                     | list.forEach(s -> s.length()); s.length()",
		"for (String s : list) { }                          | list",
		"String s = \"\" + file;                            | file",
		"point.x = 3;                                       | point.x",
		"int i = point.x + 1;                               | point.x",
		"new int[1].clone();                                | new int[1].clone()",
		"String s = java.io.File.separator;                 | java.io.File.separator",
		"synchronized (file) { }                            | synchronized (file) { }"
	})
	public void testExpression(String script, String expectedExpressions) throws Exception {
		List<String> expressions = new ArrayList<>();
		CodeParser parser = createParser(ParserSettingsBuilder.create().accessListener(access -> {
			if (access.getCause() == null) {
				expressions.add(access.getExpression());
			}
		}));
		parser.evaluate(script);
		assertEquals(expectedExpressions, String.join("; ", expressions));
		assertEquals(expectedExpressions, parser.getConstructs(script).getUses().stream()
			.filter(use -> use.getKind() != AccessKind.REFERENCE && use.getCause() == null)
			.map(ConstructUse::getExpression)
			.collect(Collectors.joining("; ")));
	}

	@Test
	public void testPosition() {
		ConstructUse use = createParser(ParserSettingsBuilder.create()).getConstructs("int i = 1;\n  file.delete();").getUses().get(0);
		assertEquals("line 2, column 8", use.getTextPosition().toString());
		assertEquals("delete".length(), use.getEnd() - use.getStart());
	}

	/**
	 * {@code ArrayList.clear()} overrides the tagged method
	 */
	@Test
	public void testTagAssignments() throws Exception {
		List<Access> accesses = new ArrayList<>();
		CodeParser parser = createParser(ParserSettingsBuilder.create()
			.tag(Collection.class.getMethod("clear"), "deletion")
			.tag(ClassMembers.methods(List.class, "clear"), "deletion", "list")
			.tagRelation("deletion", "security")
			.tagDescription("deletion", "Deletes data")
			.accessListener(accesses::add));
		String script = "new java.util.ArrayList<String>().clear();";
		parser.evaluate(script);
		List<TagAssignment> assignments = accesses.get(accesses.size() - 1).getTagAssignments();
		assertEquals(Arrays.asList(
				"deletion (Deletes data), assigned to java.util.List#clear(*), belongs to security",
				"list, assigned to java.util.List#clear(*)",
				"deletion (Deletes data), assigned to " + Collection.class.getMethod("clear") + ", belongs to security"),
			assignments.stream().map(TagAssignment::toString).sorted((a, b) -> Boolean.compare(a.contains("Collection"), b.contains("Collection"))).collect(Collectors.toList()));
		assertEquals(0, accesses.get(0).getTagAssignments().size());
		assertEquals(assignments.toString(), parser.getConstructs(script).getUses().stream()
			.filter(use -> use.getExpression().endsWith("clear()"))
			.findFirst().get().getTagAssignments().toString());
	}

	private static CodeParser createParser(ParserSettingsBuilder settings) {
		Variables variables = Variables.create()
			.createVariable("file", new java.io.File("does not exist"), true)
			.createVariable("list", dd.kms.zenodot.v2.java.types.JavaTypes.parameterized(List.class, String.class), Arrays.asList("a"), true)
			.createVariable("point", new java.awt.Point(1, 2), true);
		return Parsers.createParserBuilder(settings.reportUnknownPackages(false).build()).variables(variables).createCodeParser();
	}
}
