package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.parser.Diagnostic;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SyntaxException;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Declarations that are valid in Java, but not in scripts, give a single error that says what to do. See the concept,
 * section "Language level and scope of scripts".
 */
public class UnsupportedDeclarationTest
{
	private static final String	CLASS_ERROR	= "Class declarations are not supported. Write the statements and methods directly, without a class.";

	@Test
	public void testTypeDeclarations() {
		assertSingleError("class Main { public static void main(String[] args) { int x = 1; System.out.println(x); } }",	"class Main",	CLASS_ERROR);
		assertSingleError("import java.util.*; public final class Main<T extends List<T>> extends Object implements Runnable { }", "public final class Main", CLASS_ERROR);
		assertSingleError("interface A { int f(); }",					"interface A",			"Interface declarations are not supported.");
		assertSingleError("enum E { A, B { int f() { return 1; } } }",	"enum E",				"Enum declarations are not supported.");
		assertSingleError("record P(int x, int y) { }",				"record P",				"Record declarations are not supported.");
		assertSingleError("record P<T>(T x) { }",						"record P",				"Record declarations are not supported.");
		assertSingleError("@interface A { int value() default 1; }",	"@interface A",			"Annotation declarations are not supported.");
		assertSingleError("@java.lang.SuppressWarnings({\"a\", \"(\"}) @Deprecated class A { }", "@java.lang.SuppressWarnings({\"a\", \"(\"}) @Deprecated class A", CLASS_ERROR);
		// local classes
		assertSingleError("int x = 1; if (x > 0) { class B { } x = 2; } return x;",	"class B",	CLASS_ERROR);
		assertSingleError("Runnable r = () -> { class B { } };",		"class B",				CLASS_ERROR);
	}

	/**
	 * Braces in literals and comments do not end the body
	 */
	@Test
	public void testSkippedBody() {
		assertSingleError("class A { String s = \"}\"; char c = '}'; /* } */ // }\n String t = \"\"\"\n } \" }\n\"\"\"; }", "class A", CLASS_ERROR);
	}

	@Test
	public void testErrorsAfterDeclaration() {
		List<Diagnostic> errors = getErrors("class Helper { int unknown = foo(); } Helper h = new Helper(); int n = 1 +;");
		assertEquals(3, errors.size(), errors::toString);
		assertTrue(errors.get(1).getMessage().contains("Unknown class 'Helper'"), errors::toString);
		assertEquals(Diagnostic.Kind.SYNTAX, errors.get(2).getKind(), errors::toString);
	}

	@Test
	public void testMissingBrace() {
		String code = "class Main { void f() { }";
		List<Diagnostic> errors = getErrors(code);
		assertEquals(2, errors.size(), errors::toString);
		assertEquals(CLASS_ERROR, errors.get(0).getMessage());
		assertEquals("Expected '}'", errors.get(1).getMessage());
		assertEquals(code.length(), errors.get(1).getStart());
	}

	@Test
	public void testAnonymousClass() {
		String message = "Anonymous classes are not supported. Use a lambda if the type is a functional interface.";
		assertSingleError("Runnable r = new Runnable() { public void run() { int y = 2; } }; r.run();", "new Runnable()", message);
		assertSingleError("new Thread(new Runnable() { public void run() { } }).start();", "new Runnable()", message);
	}

	@Test
	public void testPackage() {
		assertSingleError("package foo.bar; import java.util.List; List l = null;", "package foo.bar", "Package declarations are not supported. Remove the line.");
	}

	@Test
	public void testRecordAsName() throws ParseException {
		CodeParser parser = createParser();
		assertEquals(3, parser.evaluate("int record = 1; record = 3; return record;", null));
		assertEquals(4, parser.evaluate("int record = 1; record += 3; return (record);", null));
	}

	/**
	 * A keyword may be the prefix of a name that is being typed
	 */
	@Test
	public void testKeywordAsPrefixDuringCompletion() throws ParseException {
		for (String keyword : new String[]{ "class", "package", "static", "record" }) {
			String name = keyword + "Name";
			String code = "int " + name + " = 1; " + keyword;
			List<String> completions = createParser().getCompletions(code, code.length(), null).stream()
				.map(CodeCompletion::getTextToInsert)
				.collect(Collectors.toList());
			assertTrue(completions.contains(name), completions::toString);
		}
	}

	private static void assertSingleError(String code, String expectedText, String expectedMessage) {
		SyntaxException e = assertThrows(SyntaxException.class, () -> createParser().evaluate(code, null));
		List<Diagnostic> errors = e.getErrors();
		assertEquals(1, errors.size(), errors::toString);
		assertEquals(expectedMessage, errors.get(0).getMessage());
		assertEquals(expectedText, code.substring(errors.get(0).getStart(), errors.get(0).getEnd()));
	}

	private static List<Diagnostic> getErrors(String code) {
		return assertThrows(ParseException.class, () -> createParser().evaluate(code, null)).getErrors();
	}

	private static CodeParser createParser() {
		return Parsers.createCodeParser(ParserSettingsBuilder.create().build());
	}
}
