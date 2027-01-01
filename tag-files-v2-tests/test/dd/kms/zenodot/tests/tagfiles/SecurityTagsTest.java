package dd.kms.zenodot.tests.tagfiles;

import dd.kms.zenodot.v2.core.access.AccessDecision;
import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.access.TagFile;
import dd.kms.zenodot.v2.core.access.TagRules;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.result.ConstructReport;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.api.tags.PackagePattern;
import dd.kms.zenodot.v2.tagfiles.JavaTagFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The tag files for the JDK and for Zenodot itself
 */
public class SecurityTagsTest
{
	private static final JavaTagFile	JDK		= JavaTagFile.jdk();
	private static final JavaTagFile	ZENODOT	= JavaTagFile.zenodot();

	/**
	 * Each line contains a script and the tags of all its accesses, without those they belong to
	 */
	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"new java.io.File(\"a\").getName();                                         | file reference",
		"new java.io.File(\"a\").length();                                          | file read, file reference",
		"java.nio.file.Files.delete(null);                                          | file access, file modification",
		"java.nio.file.Paths.get(\"a\").toRealPath();                               | file read, file reference",
		"new java.io.PrintStream(\"a\");                                            | file modification",
		"new java.io.PrintStream(new java.io.ByteArrayOutputStream());              | ''",
		"new java.util.Scanner(\"a\");                                              | ''",
		"new java.net.URL(\"http://localhost\").openStream();                       | file read, network access",
		"Runtime.getRuntime().exec(\"a\");                                          | external process",
		"new ProcessBuilder(\"a\").start();                                         | external process",
		"System.exit(0);                                                            | global state",
		"System.getenv();                                                           | environment",
		"Class.forName(\"a\").getMethod(\"b\").invoke(null);                        | class loading, reflection, unknown target",
		"new java.beans.Expression(null, \"a\", null).getValue();                   | reflection",
		"new Thread(() -> {}).start();                                              | thread",
		"java.util.concurrent.Executors.newCachedThreadPool().submit(() -> 1);      | thread",
		"new java.net.URLClassLoader(null).loadClass(\"a\");                         | class loading, file read, network access",
		"new javax.script.ScriptEngineManager().getEngineByName(\"a\").eval(\"b\");   | code injection",
		"java.util.Arrays.asList(1).parallelStream().count();                       | thread",
		"javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(\"a\"); | xxe",
		"javax.xml.transform.TransformerFactory.newInstance().newTransformer();     | ''",
		"java.sql.DriverManager.getConnection(\"a\").createStatement().executeQuery(\"b\"); | database access, network access",
		// tags of interfaces and super classes
		"java.util.concurrent.ThreadPoolExecutor e = null; e.execute(null);         | thread",
		"java.io.ObjectInputStream s = null; s.readObject();                        | deserialization",
		"javax.naming.InitialContext c = null; c.lookup(\"a\");                     | class loading, network access",
		"java.util.ArrayList<String> l = new java.util.ArrayList<>(); l.add(\"a\"); l.size(); l.toString(); | ''",
		"dd.kms.zenodot.v2.java.api.CodeParser p = null; p.evaluate(\"a\");         | code injection",
		"dd.kms.zenodot.v2.java.api.CompiledExpression e = null; e.evaluate();      | code injection"
	})
	public void testTags(String script, String expectedTags) {
		CodeParser parser = Parsers.createCodeParser(ParserSettingsBuilder.create().extension(JDK).extension(ZENODOT).build());
		ConstructReport report = parser.getConstructs(script);
		assertEquals(!expectedTags.contains("unknown target"), report.isComplete(), () -> report.getErrors().toString());
		Set<String> tags = report.getUses().stream().flatMap(use -> use.getTags().stream()).collect(Collectors.toCollection(TreeSet::new));
		assertEquals(expectedTags, String.join(", ", tags));
	}

	/**
	 * A host asks the user before a script changes files. Here, the user always refuses.
	 */
	@Test
	public void testListener(@TempDir Path directory) throws Exception {
		Path file = directory.resolve("a.txt");
		Files.write(file, new byte[]{ 1, 2, 3 });
		CodeParser parser = Parsers.createCodeParser(ParserSettingsBuilder.create()
			.extension(JDK)
			.accessListener(access -> {
				if (access.getTags(true).contains("file modification")) {
					throw new SecurityException("refused");
				}
			})
			.build());
		assertEquals(3L, parser.evaluate("return length();", file.toFile()));
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate("delete();", file.toFile()));
		assertInstanceOf(SecurityException.class, e.getCause());
		assertTrue(Files.exists(file));
	}

	/**
	 * An entry with a typing error would be ignored
	 */
	@Test
	public void testZenodotHasNoWarnings() {
		assertEquals(Collections.emptyList(), ZENODOT.getWarnings());
	}

	/**
	 * Only members that have been removed from Java may be missing. Older versions than Java 25 do not have all members of the file.
	 */
	@Test
	public void testJdkWarnings() {
		assumeTrue(!System.getProperty("java.specification.version").startsWith("1.") && Integer.parseInt(System.getProperty("java.specification.version")) >= 25);
		String unexpectedWarnings = JDK.getWarnings().stream()
			.map(Object::toString)
			.filter(warning -> !warning.matches(".*('javax\\.xml\\.(bind|soap|ws)\\.|'org\\.omg\\.|'java\\.applet\\.|'javax\\.management\\.loading\\.\\w*MLet|'runFinalizersOnExit').*"))
			.filter(warning -> !warning.matches(".*'java\\.lang\\.Thread(Group)?' has no method '(resume|stop|suspend)'"))
			.collect(Collectors.joining("\n"));
		assertEquals("", unexpectedWarnings);
	}

	@Test
	public void testAllTagsAreDescribed() throws Exception {
		TagFile jdk = read("jdk-tags.txt");
		TagFile zenodot = read("zenodot-tags.txt");
		for (TagFile file : new TagFile[]{ jdk, zenodot }) {
			TagFile.EntryHandler handler = entry -> assertTrue(file.getTagInfos().keySet().containsAll(entry.getTags(1)), entry::toString);
			Map<String, TagFile.EntryHandler> handlers = new HashMap<>();
			for (String keyword : new String[]{ "method", "constructor", "membersOf" }) {
				handlers.put(keyword, handler);
			}
			handlers.put("knownPackage", entry -> {});
			file.process(handlers);
			file.getTagInfos().values().forEach(info -> assertTrue(file.getTagInfos().keySet().containsAll(info.getParents())));
		}
		zenodot.getTagInfos().forEach((tag, info) -> {
			assertEquals(jdk.getTagInfos().get(tag).getDescription(), info.getDescription());
			assertEquals(jdk.getTagInfos().get(tag).getParents(), info.getParents());
		});
	}

	/**
	 * Creating an object that stands for a file does no harm, and a host that asks for "security" shall not be asked about all of its own packages. All
	 * other tags belong to "security".
	 */
	@Test
	public void testSecurity() throws Exception {
		for (String name : new String[]{ "jdk-tags.txt", "zenodot-tags.txt" }) {
			CodeParser parser = Parsers.createCodeParser(ParserSettingsBuilder.create().extension(JavaTagFile.load(read(name))).build());
			Set<String> otherTags = new TreeSet<>();
			for (String tag : read(name).getTagInfos().keySet()) {
				if (!parser.getTags().getEffectiveTags(Collections.singleton(tag)).contains("security")) {
					otherTags.add(tag);
				}
			}
			otherTags.remove("unknown package");
			assertEquals(new TreeSet<>(Arrays.asList("file", "file reference")), otherTags, name);
		}
	}

	/**
	 * All packages of the {@code java.*} modules are known, but not internal ones and those of the application
	 */
	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"java.util.List<String> l = new java.util.ArrayList<>(); l.add(\"a\");    | ''",
		// implemented by a class of an internal package
		"java.nio.file.Paths.get(\"a\").getFileName().toString();                 | file reference",
		"new dd.kms.zenodot.v2.core.access.TagFile.Entry[0].getClass();             | ''",
		"new dd.kms.zenodot.tests.tagfiles.Channel(\"a\").getName();              | unknown package",
		"new dd.kms.zenodot.tests.tagfiles.Channel(\"a\").toString();             | unknown package",
		"org.junit.jupiter.api.Assertions.fail();                                   | unknown package"
	})
	public void testKnownPackages(String script, String expectedTags) {
		CodeParser parser = Parsers.createCodeParser(ParserSettingsBuilder.create().extension(JDK).extension(ZENODOT).build());
		ConstructReport report = parser.getConstructs(script);
		assertEquals(Collections.emptyList(), report.getErrors());
		Set<String> tags = report.getUses().stream().filter(use -> use.getKind() != AccessKind.REFERENCE).flatMap(use -> use.getTags().stream()).collect(Collectors.toCollection(TreeSet::new));
		assertEquals(expectedTags, String.join(", ", tags));
	}

	/**
	 * Whoever writes an entry has looked at the package
	 */
	@Test
	public void testPackagesWithEntriesAreKnown() throws Exception {
		for (String name : new String[]{ "jdk-tags.txt", "zenodot-tags.txt" }) {
			List<PackagePattern> knownPackages = new ArrayList<>();
			Set<String> classes = new TreeSet<>();
			Map<String, TagFile.EntryHandler> handlers = new HashMap<>();
			for (String keyword : new String[]{ "method", "constructor", "membersOf" }) {
				handlers.put(keyword, entry -> classes.add(entry.getParameters().get(0).replaceFirst("[#(].*", "")));
			}
			handlers.put("knownPackage", entry -> knownPackages.add(PackagePattern.parse(entry.getParameters().get(0))));
			read(name).process(handlers);
			// the class can be a member class, and "org.omg.CORBA" is a package
			classes.removeIf(className -> Stream.iterate(className, outer -> outer.replaceFirst("\\.?[^.]*$", "")).limit(4).skip(1)
				.anyMatch(packageName -> knownPackages.stream().anyMatch(knownPackage -> knownPackage.matches(packageName))));
			assertEquals(Collections.emptySet(), classes, name);
		}
	}

	/**
	 * The same rules for the check in advance and while the script is running
	 */
	@Test
	public void testRules() throws Exception {
		TagRules rules = TagRules.builder().rule("security", AccessDecision.ASK).rule("file read", AccessDecision.ALLOW).build();
		List<String> questions = new ArrayList<>();
		CodeParser parser = Parsers.createCodeParser(ParserSettingsBuilder.create()
			.extension(JDK)
			.accessListener(access -> {
				TagRules.Result result = rules.apply(access);
				if (result.getDecision() != AccessDecision.ALLOW) {
					questions.add(access.getExpression() + ": " + result);
				}
			})
			.build());
		String script = "java.io.File f = new java.io.File(\"does not exist\"); f.exists(); f.delete(); java.nio.file.Files.exists(f.toPath());";
		parser.evaluate(script);
		List<String> expected = Arrays.asList("f.delete(): ASK because of \"file modification\" (rule for \"security\")");
		assertEquals(expected, questions);
		assertEquals(expected, parser.getConstructs(script).getUses().stream()
			.filter(use -> rules.apply(use).getDecision() != AccessDecision.ALLOW)
			.map(use -> use.getExpression() + ": " + rules.apply(use))
			.collect(Collectors.toList()));
	}

	private static TagFile read(String name) throws Exception {
		try (Reader reader = new InputStreamReader(JavaTagFile.class.getResourceAsStream(name), StandardCharsets.UTF_8)) {
			return TagFile.read(reader);
		}
	}
}
