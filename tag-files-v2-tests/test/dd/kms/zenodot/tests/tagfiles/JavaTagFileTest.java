package dd.kms.zenodot.tests.tagfiles;

import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.core.access.TagFile;
import dd.kms.zenodot.v2.core.access.TagFileException;
import dd.kms.zenodot.v2.core.access.TagFileProblem;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.result.ConstructReport;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.tagfiles.JavaTagFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@code C} in the entries stands for the qualified name of {@link Channel}
 */
public class JavaTagFileTest
{
	/**
	 * Each line contains an entry, a script and the members of the script that get the tag
	 */
	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"C#getName()                            | c.getName();                                | getName",
		"C#rename(java.lang.String)             | c.rename(\"a\");                            | rename",
		"C#rename(java.lang.String)             | c.rename(\"a\", 1);                         | ''",
		"C#rename(java.lang.String, int)        | c.rename(\"a\", 1);                         | rename",
		"C#rename(*)                            | c.rename(\"a\"); c.rename(\"a\", 1);        | rename",
		"C#format(java.lang.String, java.lang.Object...) | c.format(\"%s\", 1);               | format",
		"C#format(java.lang.String, java.lang.Object[])  | c.format(\"%s\", 1);               | format",
		"C#getValue(int[], double[][])          | c.getValue(new int[0], new double[0][0]);   | getValue",
		// type variables are replaced by their bounds, type arguments are omitted
		"C#getValues(java.lang.Class, java.util.List) | c.getValues(Integer.class, null);     | getValues",
		"java.util.List#add(java.lang.Object)   | list.add(1);                                | add",
		// written in the code, and the version with Object that the compiler generates
		"C#compareTo(C)                         | c.compareTo(c);                             | compareTo",
		"C#compareTo(java.lang.Object)          | c.compareTo(c);                             | compareTo",
		"java.lang.Comparable#compareTo(java.lang.Object) | c.compareTo(c);                   | compareTo",
		// inherited members
		"C#getId()                              | c.getId();                                  | getId",
		"C#id                                   | int i = c.id;                               | id",
		"C#toString()                           | c.toString(); list.toString();              | toString",
		"java.util.List#hashCode()              | list.hashCode();                            | hashCode",
		"java.util.List#containsAll(*)          | list.containsAll(list);                     | containsAll",
		// fields, static members, constructors
		"C#unit                                 | c.unit = \"V\";                             | unit",
		"C#MAX_LENGTH                           | int i = Channel.MAX_LENGTH;                 | MAX_LENGTH",
		"C#create(java.lang.String)             | Channel.create(\"a\");                      | create",
		"C#new()                                | new Channel();                              | C",
		"C#new(java.lang.String)                | new Channel();                              | ''",
		"C#new(*)                               | new Channel(\"a\");                         | C",
		"C#*                                    | new Channel().getName(); list.size();       | C getName",
		// member classes
		"C.State#name()                         | c.getState().name();                        | name",
		"C$State#name()                         | c.getState().name();                        | name",
		"java.lang.Enum#name()                  | c.getState().name();                        | name",
		"CBase#createBase()                     | ChannelBase.createBase();                   | createBase"
	})
	public void testEntry(String entry, String script, String expectedMembers) throws Exception {
		JavaTagFile file = load(entry + " tag");
		assertEquals(Collections.emptyList(), file.getWarnings());
		assertEquals(expectedMembers.replaceAll("\\bC\\b", Channel.class.getName()), String.join(" ", getTaggedMembers(createParser(file), script)));
	}

	private static Set<String> getTaggedMembers(CodeParser parser, String script) {
		ConstructReport report = parser.getConstructs(script);
		assertTrue(report.isComplete(), report::toString);
		return report.getUses().stream()
			.filter(use -> use.getTags().contains("tag"))
			.map(ConstructUse::getConstruct)
			.map(construct -> ((java.lang.reflect.Member) construct).getName())
			.collect(Collectors.toCollection(TreeSet::new));
	}

	@Test
	public void testClassEntry() throws Exception {
		CodeParser parser = createParser(load("C tag"));
		List<ConstructUse> uses = parser.getConstructs("Channel d = new Channel(); d.getName();").getUses().stream().filter(use -> !use.getTags().isEmpty()).collect(Collectors.toList());
		assertFalse(uses.isEmpty());
		assertTrue(uses.stream().allMatch(use -> use.getConstruct() == Channel.class), uses::toString);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"C#getNam()                   | Class 'C' has no method 'getNam()'",
		"C#rename(int)                | Class 'C' has no method 'rename(int)'",
		"C#renam(*)                   | Class 'C' has no method 'renam'",
		"C#getName                    | Class 'C' has no field 'getName'. Methods are followed by '('.",
		"C#new(int, int)              | Class 'C' has no constructor 'new(int, int)'",
		"java.util.List#new(*)        | Class 'java.util.List' has no constructor",
		"C#createBase()               | 'createBase' is static, so the entry must name the class that declares it: 'CBase'",
		"C#createBase(*)              | 'createBase' is static, so the entry must name the class that declares it: 'CBase'",
		"C#rename(String)             | Unknown class 'String'. The name must contain the package.",
		"com.example.Missing#*        | Unknown class 'com.example.Missing'",
		// packages cannot be tagged by a file
		"java.util                    | Unknown class 'java.util'"
	})
	public void testWarnings(String entry, String message) throws Exception {
		JavaTagFile file = load("// comment\n" + entry + " tag\nC#getName() tag");
		assertEquals(1, file.getWarnings().size());
		TagFileProblem warning = file.getWarnings().get(0);
		assertEquals(message.replaceAll("\\bC(?=Base\\b|\\b)", Channel.class.getName()), warning.getMessage());
		assertEquals(3, warning.getLine());
		// the other entries are used
		assertEquals(Collections.singleton("getName"), getTaggedMembers(createParser(file), "c.getName(); c.delete();"));
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"C#", "#getName()", "C#getName()x", "C#new", "C#rename(java.util.List<java.lang.String>)", "java.util.*", "C#get*", "C#rename(,)", "C##name", "C#1name", "C#rename(*,int)", ".C"
	})
	public void testErrors(String entry) {
		TagFileException e = assertThrows(TagFileException.class, () -> load("C#getName() tag\n" + entry + " tag\nC#getNam() tag\n" + entry + "x# tag"));
		assertEquals(Arrays.asList(3, 5), e.getErrors().stream().map(TagFileProblem::getLine).collect(Collectors.toList()));
	}

	/**
	 * Nobody has to know the name of the node class
	 */
	@Test
	public void testSynchronized() throws Exception {
		JavaTagFile file = load("synchronized thread");
		assertEquals(Collections.emptyList(), file.getWarnings());
		String script = "synchronized (list) { list.clear(); }";
		assertEquals(Collections.singleton("thread"), createParser(file).getConstructs(script).getTags());
		List<Object> denied = new ArrayList<>();
		CodeParser parser = Parsers.createParserBuilder(ParserSettingsBuilder.create().extension(file).accessListener(access -> {
			if (access.getTags().contains("thread")) {
				denied.add(access.getInstance());
				throw new SecurityException("denied");
			}
		}).build()).variables(createVariables()).createCodeParser();
		assertThrows(EvaluationException.class, () -> parser.evaluate(script));
		assertEquals(Collections.singletonList(Collections.emptyList()), denied);
	}

	/**
	 * Entries of a new form are skipped, e.g. one for a package
	 */
	@Test
	public void testNewerMinorVersion() throws Exception {
		JavaTagFile file = load("1.1", "java.util.* tag\n@unknown\nC#getNam() tag\nC#getName() tag");
		assertEquals(Arrays.asList(2, 3, 4), file.getWarnings().stream().map(TagFileProblem::getLine).collect(Collectors.toList()));
		assertEquals(Collections.singleton("getName"), getTaggedMembers(createParser(file), "c.getName(); list.size();"));
	}

	@Test
	public void testRelations() throws Exception {
		CodeParser parser = createParser(load("@tag tag -> allowed, reading\nC#getName() tag"));
		assertEquals(new HashSet<>(Arrays.asList("tag", "allowed", "reading")), parser.getTags().getEffectiveTags(Collections.singleton("tag")));
	}

	/**
	 * The circle consists of the relations of a file and of the settings
	 */
	@Test
	public void testCircularRelationWithSettings() throws Exception {
		JavaTagFile file = load("@tag a -> b");
		assertThrows(IllegalArgumentException.class, () -> Parsers.createCodeParser(ParserSettingsBuilder.create().extension(file).tagRelation("b", "a").build()));
	}

	/**
	 * Several files can tag the same members
	 */
	@Test
	public void testSeveralFiles() throws Exception {
		CodeParser parser = createParser(load("C#getName() tag"), load("C#* other"));
		Set<String> tags = parser.getConstructs("c.getName();").getUses().iterator().next().getTags();
		assertEquals(new HashSet<>(Arrays.asList("tag", "other")), tags);
	}

	/**
	 * The same member, written in two ways
	 */
	@Test
	public void testTagsAreMerged() throws Exception {
		CodeParser parser = createParser(load("C.State#name() tag\nC$State#name() other"));
		Set<String> tags = parser.getConstructs("c.getState().name();").getUses().get(1).getTags();
		assertEquals(new HashSet<>(Arrays.asList("tag", "other")), tags);
	}

	@Test
	public void testLoadingInitializesNoClass() throws Exception {
		Channel.numChannels = 0;
		CodeParser parser = createParser(load("C.Initialized#* tag\nC.Initialized#touch() tag"));
		assertTrue(parser.getConstructs("Channel.Initialized.touch();").isComplete());
		assertEquals(0, Channel.numChannels);
		parser.evaluate("Channel.Initialized.touch();");
		assertEquals(-1, Channel.numChannels);
	}

	/**
	 * The members of a class can only be read if the classes in their signatures exist, e.g. those of an optional library
	 */
	@Test
	public void testMissingLibrary() throws Exception {
		ClassLoader loader = new ClassLoader(getClass().getClassLoader()) {
			@Override
			protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
				if (name.equals(Library.class.getName())) {
					throw new ClassNotFoundException(name);
				}
				if (!name.startsWith("dd.kms.zenodot.")) {
					return super.loadClass(name, resolve);
				}
				Class<?> loadedClass = findLoadedClass(name);
				return loadedClass != null ? loadedClass : findClass(name);
			}

			@Override
			protected Class<?> findClass(String name) throws ClassNotFoundException {
				try (InputStream stream = getResourceAsStream(name.replace('.', '/') + ".class")) {
					if (stream == null) {
						throw new ClassNotFoundException(name);
					}
					ByteArrayOutputStream bytes = new ByteArrayOutputStream();
					byte[] buffer = new byte[4096];
					for (int length = stream.read(buffer); length >= 0; length = stream.read(buffer)) {
						bytes.write(buffer, 0, length);
					}
					return defineClass(name, bytes.toByteArray(), 0, bytes.size());
				} catch (IOException e) {
					throw new ClassNotFoundException(name, e);
				}
			}
		};
		String text = "tag file v1.0\n" + LibraryUser.class.getName() + "#read(*) tag\n" + LibraryUser.class.getName() + " tag\njava.util.List#size() tag";
		Object tagFile = loader.loadClass(TagFile.class.getName()).getMethod("parse", String.class).invoke(null, text);
		Object file = loader.loadClass(JavaTagFile.class.getName()).getMethod("load", tagFile.getClass()).invoke(null, tagFile);
		List<?> warnings = (List<?>) file.getClass().getMethod("getWarnings").invoke(file);
		assertEquals(1, warnings.size(), warnings::toString);
		String message = (String) warnings.get(0).getClass().getMethod("getMessage").invoke(warnings.get(0));
		assertTrue(message.startsWith("The members of class '" + LibraryUser.class.getName() + "' cannot be read: java.lang.NoClassDefFoundError"), message);
	}

	public static class Library {}

	public static class LibraryUser
	{
		public void read(Library library) {}
	}

	@Test
	public void testFile(@TempDir Path directory) throws Exception {
		Path path = directory.resolve("tags.txt");
		Files.write(path, "\uFEFFtag file v1.0\r\njava.util.List#size() tag\r\n".getBytes(StandardCharsets.UTF_8));
		assertEquals(Collections.singleton("size"), getTaggedMembers(createParser(JavaTagFile.load(path)), "list.size();"));
	}

	static JavaTagFile load(String text) throws TagFileException {
		return load("1.0", text);
	}

	private static JavaTagFile load(String version, String text) throws TagFileException {
		return JavaTagFile.load(TagFile.parse("tag file v" + version + "\n" + text.replaceAll("\\bC(?=Base\\b|\\b)", Channel.class.getName())));
	}

	private static CodeParser createParser(JavaTagFile... files) {
		ParserSettingsBuilder settings = ParserSettingsBuilder.create().importClasses(Channel.class, ChannelBase.class);
		for (JavaTagFile file : files) {
			settings.extension(file);
		}
		return Parsers.createParserBuilder(settings.build()).variables(createVariables()).createCodeParser();
	}

	static Variables createVariables() {
		return Variables.create()
			.createVariable("c", new Channel("a"), true)
			.createVariable("list", List.class, new ArrayList<>(), true);
	}
}
