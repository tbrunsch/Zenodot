package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.access.AccessListener;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Comparator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Default methods of lambdas and method references of the script. The expected results have been checked with javac 17.
 */
public class DefaultMethodTest
{
	@Test
	public void testDefaultMethodsOfJdk() throws ParseException {
		assertResult(1,		"Comparator<String> c = (a, b) -> a.compareTo(b); return c.reversed().compare(\"a\", \"b\");");
		assertResult("[a, ab, bb]",	"Comparator<String> c = (a, b) -> a.length() - b.length(); List<String> l = new ArrayList<>(Arrays.asList(\"bb\", \"a\", \"ab\"));"
			+ " l.sort(c.thenComparing((a, b) -> a.compareTo(b))); return l.toString();");
		assertResult(true,	"Predicate<String> p = s -> s.isEmpty(); return p.negate().and(s -> s.length() < 3).test(\"ab\");");
		assertResult(6,		"Function<String, Integer> f = String::length; return f.andThen(x -> x * 2).apply(\"abc\");");
		assertResult("ab",	"Iterable<String> it = () -> Arrays.asList(\"a\", \"b\").iterator(); StringBuilder s = new StringBuilder(); it.forEach(x -> s.append(x)); return s.toString();");
	}

	@Test
	public void testOwnInterfaces() throws ParseException {
		assertResult(3,	"Twice t = x -> x + 1; return t.twice(1);");
		// the default method of the sub interface overrides that of the super interface
		assertResult(-2,	"NegatedTwice t = x -> x + 1; return t.twice(1);");
		assertResult(-2,	"NegatedTwice n = x -> x + 1; Twice t = n; return t.twice(1);");
		// a default method with the name and number of parameters of the functional method
		assertResult(102,	"Overloaded o = s -> s.length(); return o.apply((Integer) 12);");
	}

	/**
	 * Java code that gets a lambda can call its default methods as well
	 */
	@Test
	@SuppressWarnings("unchecked")
	public void testCallByHost() throws ParseException {
		Comparator<String> comparator = (Comparator<String>) createParser(EvaluationMode.STATIC_TYPING, access -> {}).evaluate("Comparator<String> c = (a, b) -> a.compareTo(b); return c;", null);
		assertEquals(1, comparator.reversed().compare("a", "b"));
	}

	@Test
	public void testExceptions() throws ParseException {
		assertResult("failed",	"Twice t = x -> { throw new IllegalStateException(\"failed\"); }; try { return t.twice(1); } catch (IllegalStateException e) { return e.getMessage(); }");
		// a denied access in the lambda ends the run, although Java code is in between
		CodeParser parser = createParser(EvaluationMode.STATIC_TYPING, access -> {
			if (access.getConstruct().toString().contains("parseInt")) {
				throw new SecurityException("not allowed");
			}
		});
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate("Twice t = x -> Integer.parseInt(\"1\"); try { t.twice(1); } catch (Throwable e) { }", null));
		assertSame(SecurityException.class, e.getCause().getClass());
	}

	private static void assertResult(Object expectedResult, String code) throws ParseException {
		for (EvaluationMode mode : EvaluationMode.values()) {
			assertEquals(expectedResult, createParser(mode, access -> {}).evaluate(code, null), mode + ": " + code);
		}
	}

	private static CodeParser createParser(EvaluationMode mode, AccessListener listener) {
		return Parsers.createCodeParser(ParserSettingsBuilder.create()
			.importPackages("java.util", "java.util.function")
			.importClasses(Arrays.asList(Twice.class, NegatedTwice.class, Overloaded.class))
			.evaluationMode(mode)
			.accessListener(listener)
			.build());
	}

	public interface Twice
	{
		int apply(int x);

		default int twice(int x) {
			return apply(apply(x));
		}
	}

	public interface NegatedTwice extends Twice
	{
		@Override
		default int twice(int x) {
			return -apply(x);
		}
	}

	public interface Overloaded
	{
		int apply(String s);

		default int apply(Integer i) {
			return apply(i.toString()) + 100;
		}
	}
}
