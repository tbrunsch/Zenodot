package dd.kms.zenodot.v2.core.access;

import dd.kms.zenodot.v2.core.common.Nullable;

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
 * &#64;tag math; harmless, fast // Only calculates
 * &#64;tag file
 *
 * &#64;function sqrt; math
 * &#64;function load; file, slow
 * </pre>
 * <ul>
 *     <li>The first line contains the version of the format. Files with another major version are not read. In a file with a higher minor version, entries
 *     with an unknown keyword are skipped with a warning. In all other files, they are errors.</li>
 *     <li>All other lines have the form {@code @keyword parameter; parameter // comment}. The parameters and the comment are optional. A comment starts at
 *     the beginning of a line or after whitespace, so a parameter can contain {@code http://}. Empty lines are ignored.</li>
 *     <li>{@code @tag} describes a tag. The parameters are its name and the tags it belongs to (see {@link Tags}), separated by commas. The comment is
 *     the description of the tag. Everything except the name is optional, and so is the whole line. Tags may contain spaces.</li>
 * </ul>
 * This class only understands {@code @tag}. All other keywords belong to a language, which processes their entries with {@link #process(Map)}. If its
 * constructs are names, e.g. of functions, then {@link #addTo(Tags.Builder, String)} is enough. For Java, the module {@code tag-files-v2} does this.
 */
public final class TagFile
{
	private static final int		MAJOR_VERSION	= 1;
	private static final int		MINOR_VERSION	= 0;
	private static final Pattern	VERSION_LINE	= Pattern.compile("tag file v(\\d{1,5})\\.(\\d{1,5})");

	private static final Pattern	ENTRY			= Pattern.compile("@(?<keyword>[A-Za-z]\\w*)(?:\\s+(?<parameters>.*))?");
	private static final Pattern	COMMENT			= Pattern.compile("(?:^|\\s)//(?<text>.*)");
	private static final String		TAG_KEYWORD		= "tag";

	/**
	 * Most of these texts indicate that a separator has been forgotten or mistyped
	 */
	private static final String[]	NOT_IN_TAGS		= { "->", "//", ":", "(", ")", "#", "@" };

	private final List<Entry>				entries;
	private final Map<String, TagInfo>		tagInfos;
	private final boolean					newerVersion;

	private TagFile(List<Entry> entries, Map<String, TagInfo> tagInfos, boolean newerVersion) {
		this.entries = entries;
		this.tagInfos = Collections.unmodifiableMap(tagInfos);
		this.newerVersion = newerVersion;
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
	 * The tags that are described by a {@code @tag} line, in the order of the file. Entries may use other tags as well.
	 */
	public Map<String, TagInfo> getTagInfos() {
		return tagInfos;
	}

	/**
	 * Calls the handler of its keyword for each entry, in the order of the file. Entries with {@code @tag} are not among them, see {@link #getTagInfos()}.
	 *
	 * @param handlersByKeyword	the keywords of the language without {@code @}
	 * @return warnings about the entries that have been skipped because their keyword is not known and the file has a newer minor version. Check them: an
	 * access to a construct whose entry is missing is not noticed.
	 * @throws TagFileException with the errors of all entries: those of the handlers, and unknown keywords
	 */
	public List<TagFileProblem> process(Map<String, EntryHandler> handlersByKeyword) throws TagFileException {
		if (handlersByKeyword.containsKey(TAG_KEYWORD)) {
			throw new IllegalArgumentException("The keyword '@" + TAG_KEYWORD + "' has a fixed meaning");
		}
		List<TagFileProblem> errors = new ArrayList<>();
		List<TagFileProblem> warnings = new ArrayList<>();
		for (Entry entry : entries) {
			EntryHandler handler = handlersByKeyword.get(entry.getKeyword());
			if (handler != null) {
				try {
					handler.handle(entry);
				} catch (TagFileException e) {
					errors.addAll(e.getErrors());
				}
			} else if (newerVersion) {
				warnings.add(new TagFileProblem(entry.getLine(), "Skipped, because the file has a newer version: Unknown keyword '@" + entry.getKeyword() + "'"));
			} else {
				Set<String> keywords = new TreeSet<>(handlersByKeyword.keySet());
				keywords.add(TAG_KEYWORD);
				errors.add(new TagFileProblem(entry.getLine(), "Unknown keyword '@" + entry.getKeyword() + "'. Expected @" + String.join(", @", keywords)));
			}
		}
		if (!errors.isEmpty()) {
			throw new TagFileException(errors);
		}
		return Collections.unmodifiableList(warnings);
	}

	/**
	 * Adds the relations between tags, their descriptions and the tags of the entries. This suits languages that report names as constructs: each entry
	 * consists of {@code @keyword}, a name and its tags. The constructs are the names as {@code String}s. Comments after the entries are an error.
	 *
	 * @param keyword	the only keyword besides {@code @tag}, without {@code @}, e.g. "function"
	 * @return the warnings of {@link #process(Map)}
	 * @throws TagFileException see {@link #process(Map)}. In this case, nothing is added.
	 */
	public List<TagFileProblem> addTo(Tags.Builder builder, String keyword) throws TagFileException {
		Map<String, Entry> entriesByName = new LinkedHashMap<>();
		List<TagFileProblem> warnings = process(Collections.singletonMap(keyword, entry -> {
			entry.expectNoComment();
			entry.expectParameters("name", "tags");
			entry.getTags(1);
			String name = entry.getParameters().get(0);
			Entry previousEntry = entriesByName.putIfAbsent(name, entry);
			if (previousEntry != null) {
				throw entry.createException("'" + name + "' already occurs in line " + previousEntry.getLine());
			}
		}));
		tagInfos.forEach((tag, info) -> {
			info.getParents().forEach(parent -> builder.relation(tag, parent));
			if (!info.getDescription().isEmpty()) {
				builder.description(tag, info.getDescription());
			}
		});
		for (Map.Entry<String, Entry> entry : entriesByName.entrySet()) {
			builder.tag(entry.getKey(), entry.getValue().getTags(1).toArray(new String[0]));
		}
		return warnings;
	}

	/**
	 * Processes the entries with a certain keyword, see {@link #process(Map)}
	 */
	@FunctionalInterface
	public interface EntryHandler
	{
		/**
		 * @throws TagFileException if the entry is not correct, see {@link Entry#createException(String)}
		 */
		void handle(Entry entry) throws TagFileException;
	}

	/**
	 * A line with a keyword other than {@code @tag}
	 */
	public static final class Entry
	{
		private final int			line;
		private final String		keyword;
		private final List<String>	parameters;

		@Nullable
		private final String		comment;

		private Entry(int line, String keyword, List<String> parameters, @Nullable String comment) {
			this.line = line;
			this.keyword = keyword;
			this.parameters = Collections.unmodifiableList(parameters);
			this.comment = comment;
		}

		/**
		 * The number of the line, starting with 1
		 */
		public int getLine() {
			return line;
		}

		/**
		 * The keyword without {@code @}
		 */
		public String getKeyword() {
			return keyword;
		}

		/**
		 * The texts between the semicolons without whitespace at the beginning and the end. They can be empty.
		 */
		public List<String> getParameters() {
			return parameters;
		}

		/**
		 * The text after {@code //}, or {@code null} if there is no comment
		 */
		@Nullable
		public String getComment() {
			return comment;
		}

		/**
		 * Checks that the entry has these parameters and that none of them is empty
		 *
		 * @param names	describe the parameters for the error message, e.g. "name" and "tags"
		 */
		public void expectParameters(String... names) throws TagFileException {
			if (parameters.size() != names.length || parameters.contains("")) {
				throw createException("Expected '@" + keyword + " <" + String.join(">; <", names) + ">'");
			}
		}

		/**
		 * For languages that do not use the comment. If they ignored it, they could not give it a meaning later, because files could contain notes there
		 * that are not meant for it.
		 */
		public void expectNoComment() throws TagFileException {
			if (comment != null) {
				throw createException("Comments after '@" + keyword + "' entries are not allowed. Write them in a separate line.");
			}
		}

		/**
		 * Reads a parameter that consists of one or more tags, separated by commas
		 *
		 * @throws TagFileException if a tag is missing or contains a character that is not allowed
		 */
		public Set<String> getTags(int parameterIndex) throws TagFileException {
			Set<String> tags = new LinkedHashSet<>();
			for (String part : parameters.get(parameterIndex).split(",", -1)) {
				String tag = part.trim();
				if (tag.isEmpty()) {
					throw createException("Missing tag");
				}
				for (String text : NOT_IN_TAGS) {
					if (tag.contains(text)) {
						throw createException("'" + text + "' is not allowed in the tag '" + tag + "'");
					}
				}
				tags.add(tag);
			}
			return Collections.unmodifiableSet(tags);
		}

		/**
		 * Creates an exception for an error in this entry
		 */
		public TagFileException createException(String message) {
			return new TagFileException(Collections.singletonList(new TagFileProblem(line, message)));
		}

		@Override
		public String toString() {
			return "@" + keyword + (parameters.isEmpty() ? "" : " " + String.join("; ", parameters)) + (comment == null ? "" : " // " + comment);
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
		private final Map<String, TagInfo>		tagInfos			= new LinkedHashMap<>();
		private final Map<String, Integer>		linesByTag			= new HashMap<>();
		private boolean							newerVersion;
		private int								lineNumber;

		TagFile parse(List<String> lines) throws TagFileException {
			if (parseVersion(lines.isEmpty() ? "" : lines.get(0).trim())) {
				for (String line : lines) {
					lineNumber++;
					try {
						parseLine(line.trim());
					} catch (TagFileException e) {
						errors.addAll(e.getErrors());
					}
				}
				checkRelations();
			}
			if (!errors.isEmpty()) {
				errors.sort(Comparator.comparingInt(TagFileProblem::getLine));
				throw new TagFileException(errors);
			}
			return new TagFile(entries, tagInfos, newerVersion);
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

		private void parseLine(String line) throws TagFileException {
			if (lineNumber == 1) {
				// already checked
				return;
			}
			Matcher commentMatcher = COMMENT.matcher(line);
			String comment = commentMatcher.find() ? commentMatcher.group("text").trim() : null;
			String text = comment == null ? line : line.substring(0, commentMatcher.start()).trim();
			if (text.isEmpty()) {
				return;
			}
			Matcher matcher = ENTRY.matcher(text);
			if (!matcher.matches()) {
				String message = text.startsWith("tag file ") ? "The version is only allowed in the first line" : "Expected '@' and a keyword, e.g. '@" + TAG_KEYWORD + "'";
				errors.add(new TagFileProblem(lineNumber, message));
				return;
			}
			List<String> parameters = new ArrayList<>();
			if (matcher.group("parameters") != null) {
				for (String parameter : matcher.group("parameters").split(";", -1)) {
					parameters.add(parameter.trim());
				}
			}
			Entry entry = new Entry(lineNumber, matcher.group("keyword"), parameters, comment);
			if (entry.getKeyword().equals(TAG_KEYWORD)) {
				parseTagInfo(entry);
			} else {
				entries.add(entry);
			}
		}

		private void parseTagInfo(Entry entry) throws TagFileException {
			int numParameters = entry.getParameters().size();
			if (numParameters == 0 || numParameters > 2) {
				throw entry.createException("Expected '@tag <name>' or '@tag <name>; <tags it belongs to>'");
			}
			Set<String> tags = entry.getTags(0);
			if (tags.size() > 1) {
				throw entry.createException("Only one tag can be described per line");
			}
			String tag = tags.iterator().next();
			Set<String> parents = numParameters == 1 ? Collections.emptySet() : entry.getTags(1);
			Integer previousLine = linesByTag.putIfAbsent(tag, lineNumber);
			if (previousLine != null) {
				throw entry.createException("Tag '" + tag + "' already occurs in line " + previousLine);
			}
			tagInfos.put(tag, new TagInfo(parents, entry.getComment() == null ? "" : entry.getComment()));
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
	}
}
