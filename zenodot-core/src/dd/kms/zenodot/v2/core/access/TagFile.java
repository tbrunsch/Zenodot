package dd.kms.zenodot.v2.core.access;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A text file that assigns tags to constructs. Example:
 * <pre>
 * tag file v1.0
 * // functions of the calculator
 * &#64;tag math -&gt; harmless, fast: Only calculates
 * &#64;tag file
 *
 * sqrt        math
 * load(*)     file, slow
 * </pre>
 * <ul>
 *     <li>The first line contains the version of the format. Files with another major version are not read. In a file with a higher minor version, lines
 *     this class does not understand are skipped and reported by {@link #getWarnings()}. In all other files, they are errors.</li>
 *     <li>An entry consists of a construct, whitespace and one or more tags, separated by commas. Tags may contain spaces.
 *     The construct ends at the first whitespace that is not in parentheses.</li>
 *     <li>{@code @tag} describes a tag. The tags it belongs to (see {@link Tags}) follow after {@code ->}, a description after
 *     {@code :}. Both are optional, and so is the whole line.</li>
 *     <li>Empty lines and lines that start with {@code //} are ignored.</li>
 * </ul>
 * This class does not know what a construct is. A language whose constructs are names, e.g. of functions, passes the file to
 * {@link #addTo(Tags.Builder)}. Other languages translate the constructs of the {@link #getEntries() entries}. For Java, the
 * module {@code tag-files-v2} does this.
 */
public final class TagFile
{
	private static final int		MAJOR_VERSION	= 1;
	private static final int		MINOR_VERSION	= 0;
	private static final Pattern	VERSION_LINE	= Pattern.compile("tag file v(\\d{1,5})\\.(\\d{1,5})");

	private static final String		TAG_KEYWORD		= "@tag";
	private static final String		COMMENT			= "//";
	private static final String		PARENT_ARROW	= "->";
	private static final String[]	NOT_IN_TAGS		= { PARENT_ARROW, COMMENT, ":", "(", ")", "#", "@" };

	private final List<Entry>				entries;
	private final Map<String, TagInfo>		tagInfos;
	private final boolean					newerVersion;
	private final List<TagFileProblem>		warnings;

	private TagFile(List<Entry> entries, Map<String, TagInfo> tagInfos, boolean newerVersion, List<TagFileProblem> warnings) {
		this.entries = Collections.unmodifiableList(entries);
		this.tagInfos = Collections.unmodifiableMap(tagInfos);
		this.newerVersion = newerVersion;
		this.warnings = Collections.unmodifiableList(warnings);
	}

	/**
	 * Reads a file in UTF-8
	 *
	 * @throws TagFileException if the text is not correct
	 */
	public static TagFile read(Path file) throws IOException, TagFileException {
		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			return read(reader);
		}
	}

	/**
	 * Reads everything from the reader, but does not close it
	 *
	 * @throws TagFileException if the text is not correct
	 */
	public static TagFile read(Reader reader) throws IOException, TagFileException {
		List<String> lines = new ArrayList<>();
		BufferedReader bufferedReader = new BufferedReader(reader);
		for (String line = bufferedReader.readLine(); line != null; line = bufferedReader.readLine()) {
			// editors on Windows may write a byte order mark
			lines.add(lines.isEmpty() && line.startsWith("\uFEFF") ? line.substring(1) : line);
		}
		return new FileParser().parse(lines);
	}

	/**
	 * @throws TagFileException if the text is not correct
	 */
	public static TagFile parse(String text) throws TagFileException {
		try {
			return read(new StringReader(text));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/**
	 * The entries in the order of the file
	 */
	public List<Entry> getEntries() {
		return entries;
	}

	/**
	 * The tags that are described by a {@code @tag} line, in the order of the file. An entry may use other tags as well.
	 */
	public Map<String, TagInfo> getTagInfos() {
		return tagInfos;
	}

	/**
	 * Returns true if the file has a higher minor version than this class knows. A language should then ignore constructs it does not understand and warn about
	 * them, like this class does with lines.
	 */
	public boolean hasNewerVersion() {
		return newerVersion;
	}

	/**
	 * The lines that have been skipped because the file has a {@link #hasNewerVersion() newer version}. Check them: an access to a construct whose line is
	 * missing is not noticed.
	 */
	public List<TagFileProblem> getWarnings() {
		return warnings;
	}

	/**
	 * Adds the relations between tags, their descriptions and the tags of the entries. The constructs are the {@code String}s of the file. This suits
	 * languages that report names as constructs.
	 */
	public void addTo(Tags.Builder builder) {
		tagInfos.forEach((tag, info) -> {
			info.getParents().forEach(parent -> builder.relation(tag, parent));
			if (!info.getDescription().isEmpty()) {
				builder.description(tag, info.getDescription());
			}
		});
		entries.forEach(entry -> builder.tag(entry.getConstruct(), entry.getTags().toArray(new String[0])));
	}

	/**
	 * A construct with its tags
	 */
	public static final class Entry
	{
		private final int			line;
		private final String		construct;
		private final Set<String>	tags;

		private Entry(int line, String construct, Set<String> tags) {
			this.line = line;
			this.construct = construct;
			this.tags = Collections.unmodifiableSet(tags);
		}

		/**
		 * The number of the line, starting with 1
		 */
		public int getLine() {
			return line;
		}

		/**
		 * The construct without whitespace, e.g. {@code f(int,int)} for {@code f(int, int)}
		 */
		public String getConstruct() {
			return construct;
		}

		public Set<String> getTags() {
			return tags;
		}

		@Override
		public String toString() {
			return construct + " " + String.join(", ", tags);
		}
	}

	/**
	 * What a {@code @tag} line says about a tag
	 */
	public static final class TagInfo
	{
		private final Set<String>	parents;
		private final String		description;

		private TagInfo(Set<String> parents, String description) {
			this.parents = Collections.unmodifiableSet(parents);
			this.description = description;
		}

		/**
		 * The tags the tag directly belongs to, possibly empty
		 */
		public Set<String> getParents() {
			return parents;
		}

		/**
		 * The description, or an empty string if there is none
		 */
		public String getDescription() {
			return description;
		}
	}

	private static final class FileParser
	{
		private final List<TagFileProblem>		errors				= new ArrayList<>();
		private final List<Entry>				entries				= new ArrayList<>();
		private final Map<String, Integer>		linesByConstruct	= new HashMap<>();
		private final Map<String, TagInfo>		tagInfos			= new LinkedHashMap<>();
		private final Map<String, Integer>		linesByTag			= new HashMap<>();
		private final List<TagFileProblem>		warnings			= new ArrayList<>();
		private boolean							newerVersion;
		private int								lineNumber;

		TagFile parse(List<String> lines) throws TagFileException {
			if (parseVersion(lines.isEmpty() ? "" : lines.get(0).trim())) {
				for (String line : lines) {
					lineNumber++;
					parseLine(line.trim());
				}
				checkRelations();
			}
			if (!errors.isEmpty()) {
				errors.sort(Comparator.comparingInt(TagFileProblem::getLine));
				throw new TagFileException(errors);
			}
			return new TagFile(entries, tagInfos, newerVersion, warnings);
		}

		/**
		 * Returns false if the other lines cannot be read
		 */
		private boolean parseVersion(String firstLine) {
			Matcher matcher = VERSION_LINE.matcher(firstLine);
			if (!matcher.matches()) {
				errors.add(new TagFileProblem(1, "The first line must be 'tag file v" + MAJOR_VERSION + "." + MINOR_VERSION + "'"));
				return true;
			}
			if (Integer.parseInt(matcher.group(1)) != MAJOR_VERSION) {
				errors.add(new TagFileProblem(1, "Files with version " + matcher.group(1) + "." + matcher.group(2) + " cannot be read, only " + MAJOR_VERSION + ".x"));
				return false;
			}
			newerVersion = Integer.parseInt(matcher.group(2)) > MINOR_VERSION;
			return true;
		}

		private void parseLine(String line) {
			if (line.isEmpty() || line.startsWith(COMMENT)) {
				return;
			}
			if (line.startsWith("tag file ")) {
				if (lineNumber > 1) {
					error("The version is only allowed in the first line");
				}
				return;
			}
			if (line.startsWith("@")) {
				parseTagInfo(line);
			} else {
				parseEntry(line);
			}
		}

		private void parseTagInfo(String line) {
			int endOfKeyword = findWhitespace(line);
			if (!line.substring(0, endOfKeyword).equals(TAG_KEYWORD)) {
				syntaxError("Expected '" + TAG_KEYWORD + " <name>'");
				return;
			}
			String text = line.substring(endOfKeyword);
			int colon = text.indexOf(':');
			String description = colon < 0 ? "" : text.substring(colon + 1).trim();
			String relation = colon < 0 ? text : text.substring(0, colon);
			int arrow = relation.indexOf(PARENT_ARROW);
			String tag = (arrow < 0 ? relation : relation.substring(0, arrow)).trim();
			Set<String> parents = arrow < 0 ? new LinkedHashSet<>() : parseTags(relation.substring(arrow + PARENT_ARROW.length()));
			if (tag.contains(",")) {
				syntaxError("Only one tag can be described per line");
			} else if (checkTag(tag) && !isSkipped()) {
				checkIsNew(linesByTag, tag, "Tag");
				tagInfos.put(tag, new TagInfo(parents, description));
			}
		}

		private void parseEntry(String line) {
			int depth = 0;
			int end = 0;
			while (end < line.length() && (depth > 0 || !Character.isWhitespace(line.charAt(end)))) {
				char c = line.charAt(end++);
				depth += c == '(' ? 1 : c == ')' ? -1 : 0;
			}
			if (depth != 0) {
				syntaxError(depth > 0 ? "Missing ')'" : "Missing '('");
				return;
			}
			String construct = line.substring(0, end).replaceAll("\\s+", "");
			Set<String> tags = parseTags(line.substring(end));
			if (isSkipped()) {
				return;
			}
			checkIsNew(linesByConstruct, construct, "Construct");
			entries.add(new Entry(lineNumber, construct, tags));
		}

		private Set<String> parseTags(String text) {
			Set<String> tags = new LinkedHashSet<>();
			for (String part : text.split(",", -1)) {
				String tag = part.trim();
				if (checkTag(tag)) {
					tags.add(tag);
				}
			}
			return tags;
		}

		private boolean checkTag(String tag) {
			if (tag.isEmpty()) {
				syntaxError("Missing tag");
				return false;
			}
			for (String text : NOT_IN_TAGS) {
				if (tag.contains(text)) {
					syntaxError("'" + text + "' is not allowed in the tag '" + tag + "'");
					return false;
				}
			}
			return true;
		}

		private void checkIsNew(Map<String, Integer> lines, String name, String kind) {
			Integer previousLine = lines.putIfAbsent(name, lineNumber);
			if (previousLine != null) {
				error(kind + " '" + name + "' already occurs in line " + previousLine);
			}
		}

		private void checkRelations() {
			Map<String, Set<String>> parentTagsByTag = new LinkedHashMap<>();
			tagInfos.forEach((tag, info) -> parentTagsByTag.put(tag, new LinkedHashSet<>(info.getParents())));
			for (List<String> cycle = Tags.findCycle(parentTagsByTag); !cycle.isEmpty(); cycle = Tags.findCycle(parentTagsByTag)) {
				// all tags of the cycle have a line, because each has a parent
				String lastTag = cycle.get(cycle.size() - 2);
				errors.add(new TagFileProblem(linesByTag.get(lastTag), Tags.describeCycle(cycle)));
				// to find further cycles
				parentTagsByTag.get(lastTag).remove(cycle.get(cycle.size() - 1));
			}
		}

		/**
		 * The line can be correct in a newer version
		 */
		private void syntaxError(String message) {
			if (!newerVersion) {
				error(message);
			} else if (!isSkipped()) {
				warnings.add(new TagFileProblem(lineNumber, "Skipped, because the file has a newer version: " + message));
			}
		}

		private boolean isSkipped() {
			return !warnings.isEmpty() && warnings.get(warnings.size() - 1).getLine() == lineNumber;
		}

		private void error(String message) {
			errors.add(new TagFileProblem(lineNumber, message));
		}

		private static int findWhitespace(String line) {
			int end = 0;
			while (end < line.length() && !Character.isWhitespace(line.charAt(end))) {
				end++;
			}
			return end;
		}
	}
}
