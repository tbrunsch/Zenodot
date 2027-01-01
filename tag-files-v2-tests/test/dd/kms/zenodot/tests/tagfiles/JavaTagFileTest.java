package dd.kms.zenodot.tests.tagfiles;

import dd.kms.zenodot.v2.core.access.AccessKind;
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
import dd.kms.zenodot.v2.java.api.tags.JavaConstructs;
import dd.kms.zenodot.v2.java.syntax.nodes.SynchronizedNode;
import dd.kms.zenodot.v2.tagfiles.JavaTagFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.ByteArrayOutputStream;
import java.io.File;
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
import java.util.concurrent.atomic.AtomicInteger;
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
		"@method C#getName()                             | c.getName();                                | getName",
		"@method C#rename(java.lang.String)              | c.rename(\"a\");                            | rename",
		"@method C#rename(java.lang.String)              | c.rename(\"a\", 1);                         | ''",
		"@method C#rename(java.lang.String, int)         | c.rename(\"a\", 1);                         | rename",
		"@method C#rename(*)                             | c.rename(\"a\"); c.rename(\"a\", 1);        | rename",
		"@method C#format(java.lang.String, java.lang.Object...)  | c.format(\"%s\", 1);               | format",
		"@method C#format(java.lang.String, java.lang.Object[])   | c.format(\"%s\", 1);               | format",
		"@method C#getValue(int[], double[][])           | c.getValue(new int[0], new double[0][0]);   | getValue",
		// type variables are replaced by their bounds, type arguments are omitted
		"@method C#getValues(java.lang.Class, java.util.List)  | c.getValues(Integer.class, null);     | getValues",
		"@method java.util.List#add(java.lang.Object)    | list.add(1);                                | add",
		// written in the code, and the version with Object that the compiler generates
		"@method C#compareTo(C)                          | c.compareTo(c);                             | compareTo",
		"@method C#compareTo(java.lang.Object)           | c.compareTo(c);                             | compareTo",
		"@method java.lang.Comparable#compareTo(java.lang.Object)  | c.compareTo(c);                   | compareTo",
		// inherited members
		"@method C#getId()                               | c.getId();                                  | getId",
		"@field C#id                                     | int i = c.id;                               | id",
		"@method C#toString()                            | c.toString(); list.toString();              | toString",
		"@method java.util.List#hashCode()               | list.hashCode();                            | hashCode",
		"@method java.util.List#containsAll(*)           | list.containsAll(list);                     | containsAll",
		// fields, static members, constructors
		"@field C#unit                                   | c.unit = \"V\";                             | unit",
		"@field C#MAX_LENGTH                             | int i = Channel.MAX_LENGTH;                 | MAX_LENGTH",
		"@method C#create(java.lang.String)              | Channel.create(\"a\");                      | create",
		"@constructor C()                                | new Channel();                              | C",
		"@constructor C(java.lang.String)                | new Channel();                              | ''",
		"@constructor C(*)                               | new Channel(\"a\");                         | C",
		"@membersOf C                                    | new Channel().getName(); list.size();       | C getName",
		// member classes
		"@method C.State#name()                          | c.getState().name();                        | name",
		"@method C$State#name()                          | c.getState().name();                        | name",
		"@method java.lang.Enum#name()                   | c.getState().name();                        | name",
		"@method CBase#createBase()                      | ChannelBase.createBase();                   | createBase"
	})
	public void testEntry(String entry, String script, String expectedMembers) throws Exception {
		JavaTagFile file = load(entry + "; tag");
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
		CodeParser parser = createParser(load("@class C; tag"));
		List<ConstructUse> uses = parser.getConstructs("Channel d = new Channel(); d.getName();").getUses().stream().filter(use -> !use.getTags().isEmpty()).collect(Collectors.toList());
		assertFalse(uses.isEmpty());
		assertTrue(uses.stream().allMatch(use -> use.getConstruct() == Channel.class), uses::toString);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"@method C#getNam()                    | Class 'C' has no method 'getNam()'",
		"@method C#rename(int)                 | Class 'C' has no method 'rename(int)'",
		"@method C#renam(*)                    | Class 'C' has no method 'renam'",
		"@field C#getName                      | Class 'C' has no field 'getName'. Methods are followed by '('.",
		"@constructor C(int, int)              | Class 'C' has no constructor '(int, int)'",
		"@constructor java.util.List(*)        | Class 'java.util.List' has no constructor",
		"@method C#createBase()                | 'createBase' is static, so the entry must name the class that declares it: 'CBase'",
		"@method C#createBase(*)               | 'createBase' is static, so the entry must name the class that declares it: 'CBase'",
		"@method C#rename(String)              | Unknown class 'String'. The name must contain the package.",
		"@membersOf com.example.Missing        | Unknown class 'com.example.Missing'",
		// packages cannot be tagged
		"@class java.util                      | Unknown class 'java.util'",
		"@syntaxNode C                         | Class 'C' is no class of a syntax node, because it does not implement 'dd.kms.zenodot.v2.core.nodes.Node'"
	})
	public void testWarnings(String entry, String message) throws Exception {
		JavaTagFile file = load("// comment\n" + entry + "; tag\n@method C#getName(); tag");
		assertEquals(1, file.getWarnings().size());
		TagFileProblem warning = file.getWarnings().get(0);
		assertEquals(message.replaceAll("\\bC(?=Base\\b|\\b)", Channel.class.getName()), warning.getMessage());
		assertEquals(3, warning.getLine());
		// the other entries are used
		assertEquals(Collections.singleton("getName"), getTaggedMembers(createParser(file), "c.getName(); c.delete();"));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"@method C#                     | 'C#' is not correct. Expected 'package.Class#method(package.Type, int)' or 'package.Class#method(*)'.",
		"@method #getName()             | '#getName()' is not correct. Expected 'package.Class#method(package.Type, int)' or 'package.Class#method(*)'.",
		"@method C#getName()x           | 'C#getName()x' is not correct. Expected 'package.Class#method(package.Type, int)' or 'package.Class#method(*)'.",
		"@method C#unit                 | 'C#unit' is not correct. Expected 'package.Class#method(package.Type, int)' or 'package.Class#method(*)'.",
		"@method C#get*                 | 'C#get*' is not correct. Expected 'package.Class#method(package.Type, int)' or 'package.Class#method(*)'.",
		"@method C#rename(,)            | 'C#rename(,)' is not correct. Expected 'package.Class#method(package.Type, int)' or 'package.Class#method(*)'.",
		"@method C#rename(*,int)        | 'C#rename(*,int)' is not correct. Expected 'package.Class#method(package.Type, int)' or 'package.Class#method(*)'.",
		"@method C##name()              | 'C##name()' is not correct. Expected 'package.Class#method(package.Type, int)' or 'package.Class#method(*)'.",
		"@method C#rename(java.util.List<int>) | 'C#rename(java.util.List<int>)' is not correct. Write types without type arguments.",
		"@field C#getName()             | 'C#getName()' is not correct. Expected 'package.Class#field'.",
		"@field C#1name                 | 'C#1name' is not correct. Expected 'package.Class#field'.",
		"@constructor C                 | 'C' is not correct. Expected 'package.Class(package.Type, int)' or 'package.Class(*)'.",
		"@constructor C#new()           | 'C#new()' is not correct. Expected 'package.Class(package.Type, int)' or 'package.Class(*)'.",
		"@membersOf C#*                 | 'C#*' is not correct. Expected 'package.Class'.",
		"@class java.util.*             | 'java.util.*' is not correct. Expected 'package.Class'.",
		"@class .C                      | '.C' is not correct. Expected 'package.Class'.",
		// the semicolon is missing
		"@class C tag                   | 'C tag' is not correct. Expected 'package.Class'.",
		"@method C#getName(); a         | Expected '@method <method>; <tags>'",
		"@syntaxNode C; tag             | Expected '@syntaxNode <syntaxNode>; <tags>'",
		"@methd C#getName()             | Unknown keyword '@methd'. Expected @class, @constructor, @field, @knownPackage, @membersOf, @method, @synchronized, @syntaxNode, @tag",
		"@member C                      | Unknown keyword '@member'. Expected @class, @constructor, @field, @knownPackage, @membersOf, @method, @synchronized, @syntaxNode, @tag"
	})
	public void testErrors(String entry, String message) {
		// all errors are reported, but no warnings
		TagFileException e = assertThrows(TagFileException.class, () -> load("@method C#getName(); tag\n" + entry + "; tag\n@method C#getNam(); tag\n@class C#; tag"));
		assertEquals(Arrays.asList(3, 5), e.getErrors().stream().map(TagFileProblem::getLine).collect(Collectors.toList()));
		assertEquals(message.replaceAll("\\bC\\b", Channel.class.getName()), e.getErrors().get(0).getMessage());
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"@class C                       | Expected '@class <class>; <tags>'",
		"@class C;                      | Expected '@class <class>; <tags>'",
		"@class C; a,                   | Missing tag",
		"@class C; a; b                 | Expected '@class <class>; <tags>'",
		"@synchronized                  | Expected '@synchronized <tags>'",
		"@synchronized C; thread        | Expected '@synchronized <tags>'",
		// a file can contain notes, so the comments could not get a meaning later if they were ignored
		"@class C; a // to do           | Comments after '@class' entries are not allowed. Write them in a separate line.",
		"@knownPackage java.util // all |  Comments after '@knownPackage' entries are not allowed. Write them in a separate line.",
		"@knownPackage java.util; tag   | Expected '@knownPackage <package>'",
		"@knownPackage java.util.*      | 'java.util.*' is not correct. Expected 'com.example' for one package or 'com.example.**' for a package with all its subpackages.",
		"@synchronized a //             | Comments after '@synchronized' entries are not allowed. Write them in a separate line."
	})
	public void testWrongParameters(String line, String message) {
		TagFileException e = assertThrows(TagFileException.class, () -> load(line));
		assertEquals(Collections.singletonList("Line 2: " + message), e.getErrors().stream().map(TagFileProblem::toString).collect(Collectors.toList()));
	}

	@Test
	public void testDuplicates() {
		TagFileException e = assertThrows(TagFileException.class, () -> load(String.join("\n",
			"@method java.util.List#add(int, java.lang.Object); a",
			"@method java.util.List#add(int,java.lang.Object); b",
			"@class java.util.List; a",
			"@membersOf java.util.List; a",
			"@synchronized a",
			"@synchronized b")));
		assertEquals(Arrays.asList(
			"Line 3: '@method java.util.List#add(int,java.lang.Object)' already occurs in line 2",
			"Line 7: '@synchronized' already occurs in line 6"), e.getErrors().stream().map(TagFileProblem::toString).collect(Collectors.toList()));
	}

	/**
	 * The entry for the syntax of an extension. {@code synchronized} shows that the listeners get the class of the node as construct.
	 */
	@Test
	public void testSyntaxNode() throws Exception {
		JavaTagFile file = load("@syntaxNode " + SynchronizedNode.class.getName() + "; thread");
		assertEquals(Collections.emptyList(), file.getWarnings());
		assertEquals(Collections.singleton("thread"), createParser(file).getConstructs("synchronized (list) { list.clear(); }").getTags());
	}

	/**
	 * Nobody has to know the name of the node class
	 */
	@Test
	public void testSynchronized() throws Exception {
		JavaTagFile file = load("@synchronized thread");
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
	 * Only entries with an unknown keyword are skipped
	 */
	@Test
	public void testNewerMinorVersion() throws Exception {
		JavaTagFile file = load("1.1", "@unknown C; tag // comment\n@method C#getNam(); tag\n@method C#getName(); tag");
		assertEquals(Arrays.asList(2, 3), file.getWarnings().stream().map(TagFileProblem::getLine).collect(Collectors.toList()));
		assertEquals(Collections.singleton("getName"), getTaggedMembers(createParser(file), "c.getName(); list.size();"));
		TagFileException e = assertThrows(TagFileException.class, () -> load("1.1", "@unknown C\n@class C#getName(); tag\n@class C; tag // comment"));
		assertEquals(Arrays.asList(3, 4), e.getErrors().stream().map(TagFileProblem::getLine).collect(Collectors.toList()));
	}

	/**
	 * The declarations of all files and of the settings are combined
	 */
	@Test
	public void testKnownPackages() throws Exception {
		String script = "list.size(); new java.util.concurrent.atomic.AtomicInteger(); new java.io.File(\"a\"); c.getName();";
		ParserSettingsBuilder settings = ParserSettingsBuilder.create().extension(load("@knownPackage java.lang"));
		assertEquals(Arrays.asList("size", AtomicInteger.class.getName(), File.class.getName(), "getName"), getUnknown(settings, script));
		settings.extension(load("@knownPackage java.util.**")).extension(load("@knownPackage java.util"));
		assertEquals(Arrays.asList(File.class.getName(), "getName"), getUnknown(settings, script));
		settings.knownPackage("java.io");
		assertEquals(Arrays.asList("getName"), getUnknown(settings, script));
	}

	private static List<String> getUnknown(ParserSettingsBuilder settings, String script) {
		return Parsers.createParserBuilder(settings.build()).variables(createVariables()).createCodeParser().getConstructs(script).getUses().stream()
			.filter(use -> use.getKind() != AccessKind.REFERENCE && use.getTags().contains(JavaConstructs.UNKNOWN_PACKAGE_TAG))
			.map(use -> use.getConstruct() instanceof Class ? ((Class<?>) use.getConstruct()).getName() : ((java.lang.reflect.Member) use.getConstruct()).getName())
			.collect(Collectors.toList());
	}

	@Test
	public void testRelations() throws Exception {
		CodeParser parser = createParser(load("@tag tag; allowed, reading\n@method C#getName(); tag"));
		assertEquals(new HashSet<>(Arrays.asList("tag", "allowed", "reading")), parser.getTags().getEffectiveTags(Collections.singleton("tag")));
	}

	/**
	 * The circle consists of the relations of a file and of the settings
	 */
	@Test
	public void testCircularRelationWithSettings() throws Exception {
		JavaTagFile file = load("@tag a; b");
		assertThrows(IllegalArgumentException.class, () -> Parsers.createCodeParser(ParserSettingsBuilder.create().extension(file).tagRelation("b", "a").build()));
	}

	/**
	 * Several files can tag the same members
	 */
	@Test
	public void testSeveralFiles() throws Exception {
		CodeParser parser = createParser(load("@method C#getName(); tag"), load("@membersOf C; other"));
		Set<String> tags = parser.getConstructs("c.getName();").getUses().iterator().next().getTags();
		assertEquals(new HashSet<>(Arrays.asList("tag", "other")), tags);
	}

	/**
	 * The same member, written in two ways
	 */
	@Test
	public void testTagsAreMerged() throws Exception {
		CodeParser parser = createParser(load("@method C.State#name(); tag\n@method C$State#name(); other"));
		Set<String> tags = parser.getConstructs("c.getState().name();").getUses().get(1).getTags();
		assertEquals(new HashSet<>(Arrays.asList("tag", "other")), tags);
	}

	@Test
	public void testLoadingInitializesNoClass() throws Exception {
		Channel.numChannels = 0;
		CodeParser parser = createParser(load("@membersOf C.Initialized; tag\n@method C.Initialized#touch(); tag"));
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
		String text = "tag file v1.0\n@method " + LibraryUser.class.getName() + "#read(*); tag\n@class " + LibraryUser.class.getName() + "; tag\n@method java.util.List#size(); tag";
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
		Files.write(path, "\uFEFFtag file v1.0\r\n@method java.util.List#size(); tag\r\n".getBytes(StandardCharsets.UTF_8));
		assertEquals(Collections.singleton("size"), getTaggedMembers(createParser(JavaTagFile.load(path)), "list.size();"));
	}

	static JavaTagFile load(String text) throws TagFileException {
		return load("1.0", text);
	}

	private static JavaTagFile load(String version, String text) throws TagFileException {
		return JavaTagFile.load(TagFile.parse("tag file v" + version + "\n" + text.replaceAll("\\bC(?=Base\\b|\\b)", Channel.class.getName())));
	}

	private static CodeParser createParser(JavaTagFile... files) {
		ParserSettingsBuilder settings = ParserSettingsBuilder.create().reportUnknownPackages(false).importClasses(Channel.class, ChannelBase.class);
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
