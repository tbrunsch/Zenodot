package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.access.AccessTarget;
import dd.kms.zenodot.v2.core.access.TagAssignment;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.api.tags.JavaConstructs;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The package of this test stands for an unknown package
 */
public class UnknownPackageTest
{
	/**
	 * Each line contains the known packages, a script and the expressions whose accesses get the tag. The report and the listener must agree.
	 */
	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		// nothing is declared: a forgotten declaration is noticed
		"''                    | \"a\".length();                         | \"a\".length()",
		"java.lang             | \"a\".length();                         | ''",
		"java                  | \"a\".length();                         | \"a\".length()",
		"java.**               | \"a\".length(); list.size();            | ''",
		"java.util             | new java.util.ArrayList<String>();       | ''",
		"java.lang             | new java.util.ArrayList<String>();       | new java.util.ArrayList<String>()",
		// a name that only starts like a known package
		"jav.**                | \"a\".length();                         | \"a\".length()",
		"java.util.**          | java.util.concurrent.TimeUnit.valueOf(\"DAYS\"); | ''",
		"java.util             | java.util.concurrent.TimeUnit.valueOf(\"DAYS\"); | java.util.concurrent.TimeUnit.valueOf(\"DAYS\")",
		// methods that override one of a known package
		"java.**               | client.size(); client.toString();        | ''",
		// AbstractCollection.toString() and Object.toString()
		"java.util             | client.toString(); list.toString();      | list.toString()",
		"java.**               | client.send();                           | client.send()",
		"java.**               | sender.toString(); sender.send();        | sender.send()",
		"dd.kms.zenodot.tests.v2 | client.send();                         | ''",
		// an unknown class behind a known interface
		"java.**               | list.size();                             | ''",
		// static members, fields
		"java.**               | UnknownPackageTest.Client.create();      | UnknownPackageTest.Client.create()",
		"java.**               | client.name = \"a\";                     | client.name",
		"java.**               | String s = client.name;                  | client.name",
		// one question for the creation, no matter how the object is created
		"java.**               | new UnknownPackageTest.Client();         | new UnknownPackageTest.Client()",
		"java.**               | UnknownPackageTest.newObject(UnknownPackageTest.Client.class); | UnknownPackageTest.newObject(UnknownPackageTest.Client.class) UnknownPackageTest.newObject(UnknownPackageTest.Client.class)",
		"java.**               | synchronized (list) { }                  | ''",
		"java.**               | int[] a = new int[1]; a.clone();         | ''"
	})
	public void testPackages(String knownPackages, String script, String expectedExpressions) throws Exception {
		List<String> accesses = new ArrayList<>();
		CodeParser parser = Parsers.createParserBuilder(createSettings(knownPackages)
			.accessTargets(UnknownPackageTest.class.getMethod("newObject", Class.class), call -> Collections.singletonList(AccessTarget.call(call.getArgument(0))))
			.accessListener(access -> {
				if (access.getTags().contains(JavaConstructs.UNKNOWN_PACKAGE_TAG)) {
					accesses.add(access.getExpression());
				}
			})
			.build()).variables(createVariables()).createCodeParser();
		List<String> uses = parser.getConstructs(script).getUses().stream()
			.filter(use -> use.getKind() != AccessKind.REFERENCE && use.getTags().contains(JavaConstructs.UNKNOWN_PACKAGE_TAG))
			.map(use -> use.getExpression())
			.collect(Collectors.toList());
		assertEquals(expectedExpressions, String.join(" ", uses));
		parser.evaluate(script);
		assertEquals(expectedExpressions, String.join(" ", accesses));
	}

	/**
	 * With dynamic typing, the method of the class is reported instead of that of the interface
	 */
	@Test
	public void testResultDoesNotDependOnTyping() throws Exception {
		for (EvaluationMode mode : EvaluationMode.values()) {
			List<String> accesses = new ArrayList<>();
			ParserSettings settings = createSettings("java.**")
				.evaluationMode(mode)
				.accessListener(access -> accesses.add(access.getConstruct().toString().replaceFirst(".* ", "") + " " + access.getTags()))
				.build();
			Parsers.createParserBuilder(settings).variables(createVariables()).createExpressionParser().evaluate("list.size()");
			String declaringClass = mode == EvaluationMode.STATIC_TYPING ? "java.util.List" : Client.class.getName();
			assertEquals(Arrays.asList(declaringClass + ".size() []"), accesses, mode.toString());
		}
	}

	@Test
	public void testReason() {
		ParserSettings settings = ParserSettingsBuilder.create()
			.tagDescription("unknown package", "Nobody has looked at it")
			.tagRelation("unknown package", "security")
			.knownPackage("java.**")
			.build();
		CodeParser parser = Parsers.createParserBuilder(settings).variables(createVariables()).createCodeParser();
		List<TagAssignment> assignments = parser.getConstructs("client.send();").getUses().get(0).getTagAssignments();
		assertEquals("[unknown package (Nobody has looked at it), assigned to package dd.kms.zenodot.tests.v2, belongs to security]", assignments.toString());
	}

	@Test
	public void testReportCanBeSwitchedOff() {
		ParserSettings settings = ParserSettingsBuilder.create().reportUnknownPackages(false).knownPackage("java.lang").build();
		for (ParserSettings s : new ParserSettings[]{ settings, ParserSettingsBuilder.create(settings).build() }) {
			CodeParser parser = Parsers.createParserBuilder(s).variables(createVariables()).createCodeParser();
			assertEquals(Collections.emptySet(), parser.getConstructs("client.send();").getTags());
		}
	}

	@Test
	public void testDeclarationOfExtension() {
		ParserSettings settings = ParserSettingsBuilder.create().extension((grammar, resolver) -> resolver.knownPackage("dd.kms.**")).build();
		CodeParser parser = Parsers.createParserBuilder(settings).variables(createVariables()).createCodeParser();
		assertEquals(Collections.emptySet(), parser.getConstructs("client.send();").getTags());
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "**", ".**", "java.*", "java.**.util", "java.util.", "java util", "java.**.**", "1a" })
	public void testWrongPatterns(String pattern) {
		assertThrows(IllegalArgumentException.class, () -> ParserSettingsBuilder.create().knownPackage(pattern));
	}

	private static ParserSettingsBuilder createSettings(String knownPackages) {
		ParserSettingsBuilder settings = ParserSettingsBuilder.create().importClasses(UnknownPackageTest.class);
		if (!knownPackages.isEmpty()) {
			settings.knownPackage(knownPackages);
		}
		return settings;
	}

	private static Variables createVariables() {
		return Variables.create()
			.createVariable("client", new Client(), true)
			.createVariable("sender", Sender.class, new Client(), true)
			.createVariable("list", List.class, new Client(), true);
	}

	public static Object newObject(Class<?> clazz) throws Exception {
		return clazz.getConstructor().newInstance();
	}

	public interface Sender
	{
		void send();

		/**
		 * Declared again, although interfaces do not extend {@code Object}
		 */
		@Override
		String toString();
	}

	public static class Client extends AbstractList<String> implements Sender
	{
		public String name;

		public static Client create() {
			return new Client();
		}

		@Override
		public void send() {}

		@Override
		public String get(int index) {
			throw new IndexOutOfBoundsException();
		}

		@Override
		public int size() {
			return 0;
		}

		@Override
		public String toString() {
			return "client";
		}
	}
}
