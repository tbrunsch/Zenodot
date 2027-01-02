package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.core.parser.Diagnostic;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.CompiledExpression;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.SyntaxException;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.api.tags.PackageRef;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@code import} and {@code import static} at the start of a script. The imports of the settings count as if they
 * were written at the start of the script, so Java's rules for conflicts and ambiguities apply to both together.
 */
public class ImportTest
{
	private static final String	STATIC_MEMBERS_A	= "dd.kms.zenodot.tests.v2.ImportTest.StaticMembersA";
	private static final String	STATIC_MEMBERS_B	= "dd.kms.zenodot.tests.v2.ImportTest.StaticMembersB";

	private final CodeParser	parser	= createParser(ParserSettingsBuilder.create());

	@Test
	public void testSingleTypeAndOnDemandImports() throws ParseException {
		CodeParser parser = createParser(ParserSettingsBuilder.create());
		assertEquals(1, parser.evaluate("import java.util.ArrayList; ArrayList<String> l = new ArrayList<>(); l.add(\"a\"); return l.size();", null));
		assertEquals(0, parser.evaluate("import java.util.*; List<String> l = new ArrayList<>(); return l.size();", null));
		assertEquals(Map.Entry.class, parser.evaluate("import java.util.Map.*; return Entry.class;", null));
		assertEquals(Map.Entry.class, parser.evaluate("import java.util.Map.Entry; return Entry.class;", null));
	}

	@Test
	public void testStaticImports() throws ParseException {
		CodeParser parser = createParser(ParserSettingsBuilder.create());
		assertEquals(5, parser.evaluate("import static java.lang.Math.*; return max(1, 2) + abs(-3);", null));
		assertEquals(Math.PI, parser.evaluate("import static java.lang.Math.PI; return PI;", null));
		assertEquals(2, parser.evaluate("import static java.lang.Math.max; return max(1, 2);", null));
		assertEquals(Map.Entry.class, parser.evaluate("import static java.util.Map.Entry; return Entry.class;", null));
	}

	/**
	 * {@code HashMap} inherits {@code Entry} from the interface {@code Map}
	 */
	@Test
	public void testMemberTypesOfInterfaces() throws ParseException {
		assertEquals(Map.Entry.class, parser.evaluate("return java.util.HashMap.Entry.class;", null));
		assertEquals(Map.Entry.class, parser.evaluate("import java.util.HashMap.*; return Entry.class;", null));
		// through the super class and through the super interface
		assertEquals(Map.Entry.class, parser.evaluate("return java.util.jar.Attributes.Entry.class;", null));
		assertEquals(Map.Entry.class, parser.evaluate("return java.util.NavigableMap.Entry.class;", null));
		assertTrue(getCompletions("return java.util.HashMap.Ent").contains("Entry (java.util.Map)"));
		assertThrows(SemanticException.class, () -> parser.evaluate("return java.util.HashMap.Unknown.class;", null));
	}

	/**
	 * Methods with the same name from several static imports are all candidates of the overload resolution
	 */
	@Test
	public void testOverloadsFromSeveralStaticImports() throws ParseException {
		String code = "import static " + STATIC_MEMBERS_A + ".*; import static " + STATIC_MEMBERS_B + ".*; return m(1) + m(\"s\");";
		assertEquals("A.m(int)B.m(String)", parser.evaluate(code, null));
	}

	@Test
	public void testSingleStaticImportShadowsStaticImportOnDemand() throws ParseException {
		String code = "import static " + STATIC_MEMBERS_A + ".X; import static " + STATIC_MEMBERS_B + ".*; return X;";
		assertEquals(1, parser.evaluate(code, null));
	}

	@Test
	public void testLocalVariableShadowsStaticImport() throws ParseException {
		assertEquals(3.0, parser.evaluate("import static java.lang.Math.PI; double PI = 3; return PI;", null));
	}

	/**
	 * If the class of {@code this} has a method with the name, then the static imports are not searched (JLS
	 * 15.12.1)
	 */
	@Test
	public void testMethodOfThisShadowsStaticImport() throws ParseException {
		assertEquals(7, parser.evaluate("import static java.lang.Math.max; return max();", new ThisWithMax()));
		assertThrows(SemanticException.class, () -> parser.evaluate("import static java.lang.Math.max; return max(1, 2);", new ThisWithMax()));
	}

	@Test
	public void testStaticImportsInSettings() throws ParseException {
		ExpressionParser parser = createExpressionParser(ParserSettingsBuilder.create().importStaticMembers(Collections.singletonList(Math.class)));
		assertEquals(2, parser.evaluate("max(1, 2)", null));
		assertEquals(Math.PI, parser.evaluate("PI", null));
	}

	/**
	 * The imports belong to the run, so a compiled script imports again on each execution
	 */
	@Test
	public void testCompiledScriptIsExecutedTwice() throws ParseException {
		CompiledExpression compiled = parser.compile("import java.util.*; List<String> l = new ArrayList<>(); return l.size();", null);
		assertEquals(0, compiled.evaluate(null));
		assertEquals(0, compiled.evaluate(null));
	}

	/*
	 * Conflicts and ambiguities
	 */
	@Test
	public void testAmbiguousImportsOnDemand() {
		String code = "import java.util.*; import java.awt.*; List l = null;";
		SemanticException e = assertThrows(SemanticException.class, () -> parser.evaluate(code, null));
		assertEquals(code.indexOf("List"), e.getPosition());
		assertEquals("Reference to 'List' is ambiguous: java.util.List (imported by the script at position 0) and java.awt.List (imported by the script at position 20)", getMessage(e));
	}

	@Test
	public void testAmbiguityWithPackageOfSettings() {
		CodeParser parser = createParser(ParserSettingsBuilder.create().importPackages(Collections.singletonList("java.util")));
		SemanticException e = assertThrows(SemanticException.class, () -> parser.evaluate("import java.awt.*; List l = null;", null));
		assertEquals("Reference to 'List' is ambiguous: java.util.List (imported by the settings) and java.awt.List (imported by the script at position 0)", getMessage(e));
	}

	@Test
	public void testSingleTypeImportShadowsImportsOnDemand() throws ParseException {
		CodeParser parser = createParser(ParserSettingsBuilder.create().importPackages(Collections.singletonList("java.awt")));
		assertEquals(java.util.List.class, parser.evaluate("import java.util.*; import java.util.List; return List.class;", null));
	}

	@Test
	public void testConflictWithClassOfSettings() {
		CodeParser parser = createParser(ParserSettingsBuilder.create().importClasses(Collections.singletonList(java.util.List.class)));
		String code = "import java.awt.List;";
		SemanticException e = assertThrows(SemanticException.class, () -> parser.evaluate(code, null));
		assertEquals(code.indexOf("List"), e.getPosition());
		assertEquals("Conflicting imports of 'List': java.util.List (imported by the settings) and java.awt.List (imported by the script at position 0)", getMessage(e));
	}

	@Test
	public void testSameClassImportedTwice() throws ParseException {
		assertEquals(java.util.List.class, parser.evaluate("import java.util.List; import java.util.List; return List.class;", null));
	}

	@Test
	public void testAmbiguousStaticField() {
		String code = "import static " + STATIC_MEMBERS_A + ".*; import static " + STATIC_MEMBERS_B + ".*; return X;";
		SemanticException e = assertThrows(SemanticException.class, () -> parser.evaluate(code, null));
		assertEquals(code.lastIndexOf("X"), e.getPosition());
		assertEquals("Reference to 'X' is ambiguous: " + STATIC_MEMBERS_A + ".X (imported by the script at position 0) and " + STATIC_MEMBERS_B + ".X (imported by the script at position 67)", getMessage(e));
	}

	/*
	 * Errors
	 */
	@Test
	public void testImportAfterStatement() {
		String code = "int x = 1; import java.util.List;";
		SyntaxException e = assertThrows(SyntaxException.class, () -> parser.evaluate(code, null));
		assertEquals(code.indexOf("import"), e.getPosition());
		assertEquals("Imports must be at the start of the script", getMessage(e));
	}

	@Test
	public void testImportInBlock() {
		SyntaxException e = assertThrows(SyntaxException.class, () -> parser.evaluate("{ import java.util.List; }", null));
		assertEquals("Imports must be at the start of the script", getMessage(e));
	}

	@Test
	public void testUnknownNames() {
		assertSemanticError("import java.utl.List;", "utl", "Unknown class or package 'java.utl'");
		assertSemanticError("import foo.bar.*;", "foo", "Unknown package 'foo'");
		assertSemanticError("import java.util;", "util", "Expected a class, but found package 'java.util'");
		assertSemanticError("import static java.lang.Math.maxx;", "maxx", "Unknown static member 'maxx' of class 'java.lang.Math'");
	}

	@Test
	public void testStaticImportOnDemandOfClassWithoutStaticMembers() throws ParseException {
		assertEquals(1, parser.evaluate("import static java.lang.Runnable.*; return 1;", null));
	}

	/**
	 * The analysis continues with the next import
	 */
	@Test
	public void testAllErrorsInImportsAreListed() {
		String code = "import java.utl.List; import java.util.Lisst;";
		SemanticException e = assertThrows(SemanticException.class, () -> parser.evaluate(code, null));
		List<Integer> starts = e.getErrors().stream().map(Diagnostic::getStart).collect(Collectors.toList());
		assertEquals(Arrays.asList(code.indexOf("utl"), code.indexOf("Lisst")), starts, e.getErrors()::toString);
	}

	/*
	 * Construct uses
	 */
	@Test
	public void testConstructUses() throws NoSuchMethodException {
		String code = "import java.util.List; import java.io.*; import static java.lang.Math.max; return max(1, 2);";
		List<ConstructUse> uses = parser.getConstructs(code, null).getUses();
		assertTrue(containsUse(uses, code.indexOf("List"), java.util.List.class), uses::toString);
		assertTrue(containsUse(uses, code.indexOf("io"), new PackageRef("java.io")), uses::toString);
		assertTrue(containsUse(uses, code.indexOf("Math"), Math.class), uses::toString);
		assertTrue(containsUse(uses, code.lastIndexOf("max"), Math.class.getMethod("max", int.class, int.class)), uses::toString);
		assertFalse(containsUse(uses, code.indexOf("max"), Math.class.getMethod("max", int.class, int.class)), "a static import reports no member: " + uses);
	}

	@Test
	public void testImportsCauseNoAccesses() throws ParseException {
		List<Object> accessedConstructs = new ArrayList<>();
		CodeParser parser = createParser(ParserSettingsBuilder.create()
			.extension((grammar, resolver) -> resolver.accessListener(access -> accessedConstructs.add(access.getUse().getConstruct()))));
		parser.evaluate("import java.util.List; import static java.lang.Math.*; return 1;", null);
		assertEquals(Collections.emptyList(), accessedConstructs);
	}

	/*
	 * Completion
	 */
	@Test
	public void testCompletionOfImports() throws ParseException {
		assertEquals("util", getCompletions("import java.ut").get(0));
		List<String> classCompletions = getCompletions("import java.util.");
		assertTrue(classCompletions.containsAll(Arrays.asList("List (java.util)", "*")), classCompletions::toString);
		List<String> memberCompletions = getCompletions("import static java.lang.Math.");
		assertTrue(memberCompletions.containsAll(Arrays.asList("PI", "*")), memberCompletions::toString);
		assertTrue(memberCompletions.stream().anyMatch(completion -> completion.startsWith("max(")), memberCompletions::toString);
		assertFalse(getCompletions("import static java.util.").contains("*"), "no '*' after a package in a static import");
	}

	@Test
	public void testCompletionOfStaticallyImportedMembers() throws ParseException {
		List<String> completions = getCompletions("import static java.lang.Math.*; ma");
		assertTrue(completions.stream().anyMatch(completion -> completion.startsWith("max(")), completions::toString);
		List<String> singleImportCompletions = getCompletions("import static java.lang.Math.max; m");
		assertTrue(singleImportCompletions.stream().anyMatch(completion -> completion.startsWith("max(")), singleImportCompletions::toString);
		assertFalse(singleImportCompletions.stream().anyMatch(completion -> completion.startsWith("min(")), singleImportCompletions::toString);
	}

	private void assertSemanticError(String code, String errorText, String expectedMessage) {
		SemanticException e = assertThrows(SemanticException.class, () -> parser.evaluate(code, null));
		assertEquals(code.indexOf(errorText), e.getPosition(), e.getMessage());
		assertEquals(expectedMessage, getMessage(e));
	}

	/**
	 * Returns the message of the reported error without the position that the message of the exception contains
	 */
	private static String getMessage(ParseException e) {
		return e.getErrors().get(0).getMessage();
	}

	private static boolean containsUse(List<ConstructUse> uses, int start, Object construct) {
		return uses.stream().anyMatch(use -> use.getStart() == start && use.getConstruct().equals(construct));
	}

	private List<String> getCompletions(String code) throws ParseException {
		List<CodeCompletion> completions = new ArrayList<>(parser.getCompletions(code, code.length(), null));
		completions.sort(Parsers.COMPLETION_COMPARATOR);
		return completions.stream().map(CodeCompletion::toString).collect(Collectors.toList());
	}

	private static CodeParser createParser(ParserSettingsBuilder settingsBuilder) {
		return Parsers.createCodeParser(settingsBuilder.build());
	}

	private static ExpressionParser createExpressionParser(ParserSettingsBuilder settingsBuilder) {
		return Parsers.createExpressionParser(settingsBuilder.build());
	}

	public static class StaticMembersA
	{
		public static int		X	= 1;

		public static String m(int i) {
			return "A.m(int)";
		}
	}

	public static class StaticMembersB
	{
		public static int		X	= 2;

		public static String m(String s) {
			return "B.m(String)";
		}
	}

	public static class ThisWithMax
	{
		public int max() {
			return 7;
		}
	}
}
