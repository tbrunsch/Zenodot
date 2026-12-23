package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.result.ConstructReport;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A host that checks the report before it evaluates a text must be able to see that uses may be missing
 */
public class ConstructReportTest
{
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testCompleteReport(EvaluationMode mode) throws ParseException {
		CodeParser parser = createParser(mode);
		String code = "Object o = getObject(); return o.toString();";
		for (ConstructReport report : new ConstructReport[]{ parser.getConstructs(code, new TestClass()), parser.compile(code, new TestClass()).getConstructs() }) {
			assertTrue(report.isComplete());
			assertTrue(report.getErrors().isEmpty());
			assertEquals(3, report.getUses().size(), report::toString);
		}
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testErrorsMakeTheReportIncomplete(EvaluationMode mode) {
		CodeParser parser = createParser(mode);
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
	 * Under dynamic typing, {@code clear} is found in the runtime class. That is no error, but it is missing in the
	 * report.
	 */
	@Test
	public void testMemberResolvedAtRuntime() throws ParseException {
		CodeParser parser = createParser(EvaluationMode.DYNAMIC_TYPING);
		String code = "Object o = getObject(); o.clear(); return 1;";
		for (ConstructReport report : new ConstructReport[]{ parser.getConstructs(code, new TestClass()), parser.compile(code, new TestClass()).getConstructs() }) {
			assertFalse(report.isComplete());
			assertTrue(report.getErrors().isEmpty(), report::toString);
		}
	}

	/**
	 * The analysis must not allocate memory of a size the script chooses
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testAnalysisCreatesNoArrays(EvaluationMode mode) {
		assertTrue(createParser(mode).getConstructs("long[] a = new long[Integer.MAX_VALUE]; return a.length;").isComplete());
	}

	private static CodeParser createParser(EvaluationMode mode) {
		return Parsers.createCodeParser(ParserSettingsBuilder.create().evaluationMode(mode).build());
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
