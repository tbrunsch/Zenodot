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
		"@tag math -> allowed, fast functions: Only calculates: no files",
		"  @tag\tfile",
		"",
		"sqrt     math",
		"  // another comment",
		"load(int, *)\tfile access,slow"
	};

	@Test
	void testFormat() throws TagFileException {
		TagFile file = TagFile.parse(String.join("\n", LINES));
		assertEquals(Arrays.asList("sqrt math", "load(int,*) file access, slow"), file.getEntries().stream().map(TagFile.Entry::toString).collect(Collectors.toList()));
		assertEquals(Arrays.asList(6, 8), file.getEntries().stream().map(TagFile.Entry::getLine).collect(Collectors.toList()));
		assertEquals(Arrays.asList("math", "file"), Arrays.asList(file.getTagInfos().keySet().toArray()));
		TagFile.TagInfo math = file.getTagInfos().get("math");
		assertEquals(set("allowed", "fast functions"), math.getParents());
		assertEquals("Only calculates: no files", math.getDescription());
		assertEquals(Collections.emptySet(), file.getTagInfos().get("file").getParents());
		assertEquals("", file.getTagInfos().get("file").getDescription());
	}

	/**
	 * Editors on Windows write other line ends and possibly a byte order mark
	 */
	@Test
	void testWindowsFile(@TempDir Path directory) throws IOException, TagFileException {
		Path path = directory.resolve("tags.txt");
		Files.write(path, ("\uFEFF" + String.join("\r\n", LINES) + "\r\n").getBytes(StandardCharsets.UTF_8));
		TagFile file = TagFile.read(path);
		assertEquals(TagFile.parse(String.join("\n", LINES)).getEntries().toString(), file.getEntries().toString());
		assertEquals(2, file.getTagInfos().size());
	}

	@Test
	void testEmptyFile() throws TagFileException {
		assertTrue(TagFile.parse("tag file v1.0").getEntries().isEmpty());
	}

	@Test
	void testAddToTags() throws TagFileException {
		Tags.Builder builder = Tags.builder();
		TagFile.parse(String.join("\n", LINES)).addTo(builder);
		Tags tags = builder.build();
		assertEquals(set("math"), tags.getTags("sqrt", false));
		assertEquals(set("math", "allowed", "fast functions"), tags.getTags("sqrt", true));
		assertEquals(Collections.emptySet(), tags.getTags("exit", true));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"sqrt                   | Missing tag",
		"sqrt a,                | Missing tag",
		"sqrt a,,b              | Missing tag",
		"load(int a             | Missing ')'",
		"load) a                | Missing '('",
		"sqrt a // comment      | '//' is not allowed in the tag 'a // comment'",
		"load (int) a           | '(' is not allowed in the tag '(int) a'",
		"sqrt a -> b            | '->' is not allowed in the tag 'a -> b'",
		"@tag                   | Missing tag",
		"@tag a ->              | Missing tag",
		"@tag a, b -> c         | Only one tag can be described per line",
		"@tags a                | Expected '@tag <name>'",
		"@tag a -> a            | Circular tag relation: a -> a"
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
			"@tag a -> b",
			"@tag b -> a, c",
			"@tag c -> b",
			"f(int, int) a",
			"g",
			"f(int,int) b",
			"@tag c"));
		assertEquals(Arrays.asList(
			"Line 3: Circular tag relation: a -> b -> a",
			"Line 6: Missing tag",
			"Line 7: Construct 'f(int,int)' already occurs in line 5",
			"Line 8: Tag 'c' already occurs in line 4"), errors.stream().map(TagFileProblem::toString).collect(Collectors.toList()));
	}

	@Test
	void testSeveralCycles() {
		List<TagFileProblem> errors = getErrors("tag file v1.0\n@tag a -> b\n@tag b -> a, c\n@tag c -> b");
		assertEquals(Arrays.asList(3, 4), errors.stream().map(TagFileProblem::getLine).collect(Collectors.toList()));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"''              | The first line must be 'tag file v1.0'",
		"// comment      | The first line must be 'tag file v1.0'",
		"sqrt math       | The first line must be 'tag file v1.0'",
		"tag file 1.0    | The first line must be 'tag file v1.0'",
		"tag file v1     | The first line must be 'tag file v1.0'",
		"tag file v2.0   | Files with version 2.0 cannot be read, only 1.x",
		"tag file v0.9   | Files with version 0.9 cannot be read, only 1.x"
	})
	void testWrongVersion(String firstLine, String message) {
		List<TagFileProblem> errors = getErrors(firstLine + "\nload file");
		assertEquals(Collections.singletonList("Line 1: " + message), errors.stream().map(TagFileProblem::toString).collect(Collectors.toList()));
	}

	/**
	 * Happens if files are joined. The line would otherwise be an entry for "tag" with the tag "file v1.0".
	 */
	@Test
	void testVersionInOtherLine() {
		assertEquals("Line 3: The version is only allowed in the first line", getErrors("tag file v1.0\nsqrt math\ntag file v1.0").get(0).toString());
	}

	/**
	 * Lines of an unknown kind are skipped as a whole, the others are used
	 */
	@Test
	void testNewerMinorVersion() throws TagFileException {
		TagFile file = TagFile.parse(String.join("\n",
			"tag file v1.1",
			"@tag math -> fast",
			"@argument load 0",
			"@tag slow(1) -> fast(2)",
			"sqrt math",
			"load file, slow(1), slow(2)"));
		assertTrue(file.hasNewerVersion());
		assertEquals(Collections.singleton("math"), file.getTagInfos().keySet());
		assertEquals("[sqrt math]", file.getEntries().toString());
		assertEquals(Arrays.asList(3, 4, 6), file.getWarnings().stream().map(TagFileProblem::getLine).collect(Collectors.toList()));
		assertEquals("Skipped, because the file has a newer version: Expected '@tag <name>'", file.getWarnings().get(0).getMessage());
	}

	/**
	 * A minor version does not change the meaning of the lines that are already known
	 */
	@Test
	void testContradictionsInNewerMinorVersion() {
		List<TagFileProblem> errors = getErrors("tag file v1.1\n@tag a -> a\nsqrt a\nsqrt b");
		assertEquals(Arrays.asList(2, 4), errors.stream().map(TagFileProblem::getLine).collect(Collectors.toList()));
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
		return assertThrows(TagFileException.class, () -> TagFile.parse(text)).getErrors();
	}

	private static HashSet<String> set(String... elements) {
		return new HashSet<>(Arrays.asList(elements));
	}
}
