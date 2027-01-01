package dd.kms.zenodot.tests.v2;

import com.google.common.collect.ImmutableSet;
import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.result.ConstructReport;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A host that checks the report before it evaluates a text must be able to see that uses may be missing
 */
public class ConstructReportTest
{
	@Test
	public void testCompleteReport() throws ParseException {
		CodeParser parser = createParser();
		String code = "Object o = getObject(); return o.toString();";
		for (ConstructReport report : new ConstructReport[]{ parser.getConstructs(code, new TestClass()), parser.compile(code, new TestClass()).getConstructs() }) {
			assertTrue(report.isComplete());
			assertTrue(report.getErrors().isEmpty());
			assertEquals(3, report.getUses().size(), report::toString);
		}
	}

	/**
	 * The tags contain those they belong to. Naming a class does nothing, so its tags do not count.
	 */
	@Test
	public void testTags() throws Exception {
		CodeParser parser = Parsers.createCodeParser(ParserSettingsBuilder.create()
			.reportUnknownPackages(false)
			.tag(List.class.getMethod("clear"), "delete")
			.tagRelation("delete", "critical")
			.tag(Object.class.getMethod("toString"), "text")
			.tag(Runtime.class, "runtime")
			.build());
		assertEquals(ImmutableSet.of("delete", "critical", "text"), parser.getConstructs("Object o = Runtime.class; o.toString(); new java.util.ArrayList<String>().clear();").getTags());
		assertEquals(ImmutableSet.of(), parser.getConstructs("Object o = Runtime.class;").getTags());
		// tags of what has been found
		ConstructReport incompleteReport = parser.getConstructs("Object o = 1; o.toString(); o.foo();");
		assertFalse(incompleteReport.isComplete());
		assertEquals(ImmutableSet.of("text"), incompleteReport.getTags());
	}

	@Test
	public void testErrorsMakeTheReportIncomplete() {
		CodeParser parser = createParser();
		ConstructReport syntaxError = parser.getConstructs("getObject(; System.exit(0);", new TestClass());
		assertFalse(syntaxError.isComplete());
		assertFalse(syntaxError.getErrors().isEmpty());
		// what has been found is reported nevertheless
		assertTrue(syntaxError.getUses().stream().map(ConstructUse::getConstruct).anyMatch(System.class::equals));

		ConstructReport semanticError = parser.getConstructs("unknown(getObject()); return 1;", new TestClass());
		assertFalse(semanticError.isComplete());
		assertEquals(1, semanticError.getErrors().size());
	}

	/**
	 * In an expression under dynamic typing, {@code clear} is found in the runtime class. That is no error, but it is
	 * missing in the report.
	 */
	@Test
	public void testMemberResolvedAtRuntime() throws ParseException {
		ExpressionParser parser = Parsers.createExpressionParser(ParserSettingsBuilder.create().evaluationMode(EvaluationMode.DYNAMIC_TYPING).build());
		String expression = "getObject().clear()";
		for (ConstructReport report : new ConstructReport[]{ parser.getConstructs(expression, new TestClass()), parser.compile(expression, new TestClass()).getConstructs() }) {
			assertFalse(report.isComplete());
			assertTrue(report.getErrors().isEmpty(), report::toString);
		}
	}

	/**
	 * The analysis must not allocate memory of a size the script chooses
	 */
	@Test
	public void testAnalysisCreatesNoArrays() {
		assertTrue(createParser().getConstructs("long[] a = new long[Integer.MAX_VALUE]; return a.length;").isComplete());
	}

	private static CodeParser createParser() {
		return Parsers.createCodeParser(ParserSettingsBuilder.create().build());
	}

	public static class TestClass
	{
		public Object getObject() {
			List<String> list = new ArrayList<>();
			list.add("a");
			return list;
		}
	}
}
