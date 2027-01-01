package dd.kms.zenodot.v2.core;

import dd.kms.zenodot.v2.core.access.TagFile;
import dd.kms.zenodot.v2.core.access.TagFileException;
import dd.kms.zenodot.v2.core.access.TagFileProblem;
import dd.kms.zenodot.v2.core.access.Tags;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class TagFileTest
{
	private static final String[]	LINES	= {
		"tag file v1.0",
		"// functions",
		"@tag math; allowed, fast functions // Only calculates; no files: http://localhost // really",
		"  @tag\tfile",
		"",
		"@function sqrt;     math",
		"  // another comment",
		"@function\tload ;\tfile access,slow"
	};

	@Test
	void testFormat() throws TagFileException {
		TagFile file = TagFile.parse(String.join("\n", LINES));
		List<TagFile.Entry> entries = getEntries(file);
		assertEquals(Arrays.asList("@function sqrt; math", "@function load; file access,slow"), entries.stream().map(TagFile.Entry::toString).collect(Collectors.toList()));
		assertEquals(Arrays.asList(6, 8), entries.stream().map(TagFile.Entry::getLine).collect(Collectors.toList()));
		assertEquals(set("file access", "slow"), entries.get(1).getTags(1));
		assertEquals(Arrays.asList("math", "file"), Arrays.asList(file.getTagInfos().keySet().toArray()));
		TagFile.TagInfo math = file.getTagInfos().get("math");
		assertEquals(set("allowed", "fast functions"), math.getParents());
		assertEquals("Only calculates; no files: http://localhost // really", math.getDescription());
		assertEquals(Collections.emptySet(), file.getTagInfos().get("file").getParents());
		assertEquals("", file.getTagInfos().get("file").getDescription());
	}

	/**
	 * The meaning of parameters and comments is up to the language
	 */
	@ParameterizedTest
	@CsvSource(delimiter = '|', nullValues = "null", value = {
		"@function                          | ''               | null",
		"@function a                        | [a]              | null",
		"@function a b; c , d;;             | [a b][c , d][][] | null",
		"@function //                       | ''               | ''",
		"@function a // b // c; d           | [a]              | b // c; d",
		"@function http://localhost; a//b   | [http://localhost][a//b] | null",
		"@function a; //b                   | [a][]            | b"
	})
	void testEntry(String line, String parameters, String comment) throws TagFileException {
		TagFile.Entry entry = getEntries(TagFile.parse("tag file v1.0\n" + line)).get(0);
		assertEquals("function", entry.getKeyword());
		assertEquals(parameters, entry.getParameters().stream().map(parameter -> "[" + parameter + "]").collect(Collectors.joining()));
		assertEquals(comment, entry.getComment());
	}

	private static List<TagFile.Entry> getEntries(TagFile file) throws TagFileException {
		List<TagFile.Entry> entries = new ArrayList<>();
		assertEquals(Collections.emptyList(), file.process(Collections.singletonMap("function", entries::add)));
		return entries;
	}

	/**
	 * Editors on Windows write other line ends and possibly a byte order mark
	 */
	@Test
	void testWindowsFile(@TempDir Path directory) throws IOException, TagFileException {
		Path path = directory.resolve("tags.txt");
		Files.write(path, ("\uFEFF" + String.join("\r\n", LINES) + "\r\n").getBytes(StandardCharsets.UTF_8));
		TagFile file = TagFile.read(path);
		assertEquals(getEntries(TagFile.parse(String.join("\n", LINES))).toString(), getEntries(file).toString());
		assertEquals(2, file.getTagInfos().size());
	}

	@Test
	void testEmptyFile() throws TagFileException {
		assertEquals(Collections.emptyList(), getEntries(TagFile.parse("tag file v1.0")));
	}

	@Test
	void testAddToTags() throws TagFileException {
		Tags.Builder builder = Tags.builder();
		TagFile.parse(String.join("\n", LINES)).addTo(builder, "function");
		Tags tags = builder.build();
		assertEquals(set("math"), tags.getTags("sqrt", false));
		assertEquals(set("math", "allowed", "fast functions"), tags.getTags("sqrt", true));
		assertEquals(Collections.emptySet(), tags.getTags("exit", true));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"@function sqrt                   | Expected '@function <name>; <tags>'",
		"@function ; a                    | Expected '@function <name>; <tags>'",
		"@function sqrt; a; b             | Expected '@function <name>; <tags>'",
		"@function sqrt; a,               | Missing tag",
		"@function sqrt; a,,b             | Missing tag",
		"@function sqrt; a//comment       | '//' is not allowed in the tag 'a//comment'",
		"@function sqrt; a // comment     | Comments after '@function' entries are not allowed. Write them in a separate line.",
		"@function sqrt; a -> b           | '->' is not allowed in the tag 'a -> b'",
		"@functions sqrt; a               | Unknown keyword '@functions'. Expected @function, @tag",
		"@                                | Expected '@' and a keyword, e.g. '@tag'",
		"@ tag a                          | Expected '@' and a keyword, e.g. '@tag'",
		"@tag; a                          | Expected '@' and a keyword, e.g. '@tag'",
		"sqrt a                           | Expected '@' and a keyword, e.g. '@tag'",
		"@tag                             | Expected '@tag <name>' or '@tag <name>; <tags it belongs to>'",
		"@tag a; b; c                     | Expected '@tag <name>' or '@tag <name>; <tags it belongs to>'",
		"@tag a;                          | Missing tag",
		"@tag ; a                         | Missing tag",
		"@tag a -> b: c                   | '->' is not allowed in the tag 'a -> b: c'",
		"@tag a, b; c                     | Only one tag can be described per line",
		"@tag a; a                        | Circular tag relation: a -> a"
	})
	void testErrors(String line, String message) {
		TagFileProblem error = getErrors("tag file v1.0\n" + line).get(0);
		assertEquals(message, error.getMessage());
		assertEquals(2, error.getLine());
	}

	@Test
	void testAllErrorsAreReported() {
		List<TagFileProblem> errors = getErrors(String.join("\n",
			"tag file v1.0",
			"@tag a; b",
			"@tag b; a, c",
			"@tag c; b",
			"f",
			"@tag c"));
		assertEquals(Arrays.asList(
			"Line 3: Circular tag relation: a -> b -> a",
			"Line 4: Circular tag relation: b -> c -> b",
			"Line 5: Expected '@' and a keyword, e.g. '@tag'",
			"Line 6: Tag 'c' already occurs in line 4"), errors.stream().map(TagFileProblem::toString).collect(Collectors.toList()));
		errors = getErrors("tag file v1.0\n@function f; a\n@function g\n@unknown\n@function f; b");
		assertEquals(Arrays.asList(
			"Line 3: Expected '@function <name>; <tags>'",
			"Line 4: Unknown keyword '@unknown'. Expected @function, @tag",
			"Line 5: 'f' already occurs in line 2"), errors.stream().map(TagFileProblem::toString).collect(Collectors.toList()));
	}

	/**
	 * The language does not get half of the file
	 */
	@Test
	void testNothingIsAddedIfThereAreErrors() throws TagFileException {
		Tags.Builder builder = Tags.builder();
		TagFile file = TagFile.parse("tag file v1.0\n@tag a; b\n@function f; a\n@function g");
		assertThrows(TagFileException.class, () -> file.addTo(builder, "function"));
		assertEquals(Collections.emptySet(), builder.build().getTags("f", false));
		assertEquals(set("a"), builder.build().getEffectiveTags(set("a")));
	}

	@Test
	void testTagKeywordIsReserved() throws TagFileException {
		TagFile file = TagFile.parse("tag file v1.0");
		assertThrows(IllegalArgumentException.class, () -> file.addTo(Tags.builder(), "tag"));
	}

	@Test
	void testSeveralCycles() {
		List<TagFileProblem> errors = getErrors("tag file v1.0\n@tag a; b\n@tag b; a, c\n@tag c; b");
		assertEquals(Arrays.asList(3, 4), errors.stream().map(TagFileProblem::getLine).collect(Collectors.toList()));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"''              | The first line must be 'tag file v1.0'",
		"// comment      | The first line must be 'tag file v1.0'",
		"@tag math       | The first line must be 'tag file v1.0'",
		"tag file 1.0    | The first line must be 'tag file v1.0'",
		"tag file v1     | The first line must be 'tag file v1.0'",
		"tag file v2.0   | Files with version 2.0 cannot be read, only 1.x",
		"tag file v0.9   | Files with version 0.9 cannot be read, only 1.x"
	})
	void testWrongVersion(String firstLine, String message) {
		List<TagFileProblem> errors = getErrors(firstLine + "\n@function load; file");
		assertEquals(Collections.singletonList("Line 1: " + message), errors.stream().map(TagFileProblem::toString).collect(Collectors.toList()));
	}

	/**
	 * Happens if files are joined.
	 */
	@Test
	void testVersionInOtherLine() {
		assertEquals("Line 3: The version is only allowed in the first line", getErrors("tag file v1.0\n@function sqrt; math\ntag file v1.0").get(0).toString());
	}

	/**
	 * Entries with an unknown keyword are skipped, the others are used
	 */
	@Test
	void testNewerMinorVersion() throws TagFileException {
		TagFile file = TagFile.parse("tag file v1.1\n@tag math; fast\n@argument load; 0 // comment\n@function sqrt; math");
		Tags.Builder builder = Tags.builder();
		List<TagFileProblem> warnings = file.addTo(builder, "function");
		assertEquals(Collections.singletonList("Line 3: Skipped, because the file has a newer version: Unknown keyword '@argument'"), warnings.stream().map(TagFileProblem::toString).collect(Collectors.toList()));
		assertEquals(set("math", "fast"), builder.build().getTags("sqrt", true));
	}

	/**
	 * A minor version only adds keywords. Otherwise, an older version would lose the tags of entries it only partly understands.
	 */
	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"@tag a; a",
		"@tag a; b; c",
		"@tag slow(1)",
		"sqrt math",
		"@function sqrt; math; 0",
		"@function sqrt; math // comment"
	})
	void testErrorsInNewerMinorVersion(String line) {
		assertEquals(Collections.singletonList(2), getErrors("tag file v1.1\n" + line).stream().map(TagFileProblem::getLine).collect(Collectors.toList()));
	}

	@Test
	void testCircularRelationsOfTags() {
		Tags.Builder builder = Tags.builder().relation("a", "b").relation("a", "c").relation("b", "d").relation("c", "d");
		// two ways from a to d are no cycle
		assertEquals(set("a", "b", "c", "d"), builder.build().getEffectiveTags(set("a")));
		IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> builder.relation("d", "b").build());
		assertEquals("Circular tag relation: b -> d -> b", e.getMessage());
	}

	private static List<TagFileProblem> getErrors(String text) {
		return assertThrows(TagFileException.class, () -> TagFile.parse(text).addTo(Tags.builder(), "function")).getErrors();
	}

	private static HashSet<String> set(String... elements) {
		return new HashSet<>(Arrays.asList(elements));
	}
}
