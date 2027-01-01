package dd.kms.zenodot.v2.tagfiles;

import dd.kms.zenodot.v2.core.access.TagFile;
import dd.kms.zenodot.v2.core.access.TagFileException;
import dd.kms.zenodot.v2.core.access.TagFileProblem;
import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.java.api.ResolverBuilder;
import dd.kms.zenodot.v2.java.api.ZenodotExtension;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A {@link TagFile} whose constructs are written as follows:
 * <table>
 *     <caption>Constructs</caption>
 *     <tr><td>{@code com.example.Channel#rename(java.lang.String)}</td><td>a method</td></tr>
 *     <tr><td>{@code com.example.Channel#rename(*)}</td><td>all methods with this name</td></tr>
 *     <tr><td>{@code com.example.Channel#name}</td><td>a field</td></tr>
 *     <tr><td>{@code com.example.Channel#new(java.lang.String)}</td><td>a constructor</td></tr>
 *     <tr><td>{@code com.example.Channel#new(*)}</td><td>all constructors</td></tr>
 *     <tr><td>{@code com.example.Channel#*}</td><td>all members</td></tr>
 *     <tr><td>{@code com.example.Channel}</td><td>the class itself, but not its members; also the node class of an extension</td></tr>
 *     <tr><td>{@code synchronized}</td><td>{@code synchronized} statements</td></tr>
 * </table>
 * Class names are always qualified, also in parameter lists. Member classes are separated by {@code .} or {@code $}. Parameter types are
 * written without type arguments; a type variable such as {@code T} is replaced by its bound, usually {@code java.lang.Object}.<br>
 * <br>
 * Which accesses an entry refers to is described in {@link dd.kms.zenodot.v2.java.api.tags.ClassMembers}.<br>
 * <br>
 * Loading the file loads the classes, but does not initialize them. Entries whose class or member does not exist are ignored and
 * reported by {@link #getWarnings()}. Check the warnings: an access to such a construct is not noticed.
 */
public final class JavaTagFile implements ZenodotExtension
{
	private final TagFile					file;
	private final Map<Object, Set<String>>	tagsByConstruct;
	private final List<TagFileProblem>		warnings;

	private JavaTagFile(TagFile file, Map<Object, Set<String>> tagsByConstruct, List<TagFileProblem> warnings) {
		this.file = file;
		this.tagsByConstruct = Collections.unmodifiableMap(tagsByConstruct);
		this.warnings = Collections.unmodifiableList(warnings);
	}

	/**
	 * Loads a file in UTF-8
	 *
	 * @throws TagFileException if the text is not correct
	 */
	public static JavaTagFile load(Path file) throws IOException, TagFileException {
		return load(TagFile.read(file));
	}

	/**
	 * @throws TagFileException if a construct of the file does not have one of the forms described above
	 */
	public static JavaTagFile load(TagFile file) throws TagFileException {
		Map<Object, Set<String>> tagsByConstruct = new LinkedHashMap<>();
		List<TagFileProblem> errors = new ArrayList<>();
		List<TagFileProblem> warnings = new ArrayList<>(file.getWarnings());
		for (TagFile.Entry entry : file.getEntries()) {
			try {
				Object construct = ConstructParser.parse(entry.getConstruct());
				tagsByConstruct.computeIfAbsent(construct, c -> new LinkedHashSet<>()).addAll(entry.getTags());
			} catch (ConstructParser.InvalidConstructException e) {
				(file.hasNewerVersion() ? warnings : errors).add(new TagFileProblem(entry.getLine(), e.getMessage()));
			} catch (ConstructParser.UnknownConstructException e) {
				warnings.add(new TagFileProblem(entry.getLine(), e.getMessage()));
			}
		}
		if (!errors.isEmpty()) {
			throw new TagFileException(errors);
		}
		warnings.sort(Comparator.comparingInt(TagFileProblem::getLine));
		return new JavaTagFile(file, tagsByConstruct, warnings);
	}

	/**
	 * Security tags for the public API of the {@code java.*} modules of Java 8 to 25, e.g. "file modification" for
	 * {@code Files.write}. The common parent of the tags for calls that can do harm or reveal data is "security". The tags are described in the
	 * file {@code jdk-tags.txt}. Which members exist depends on the version of Java, so
	 * {@link #getWarnings()} is usually not empty.<br>
	 * <br>
	 * The file names what is known to be dangerous. This helps to ask a user before an access, but it is only
	 * one layer of protection: other libraries are missing, and so are members nobody has thought of.
	 */
	public static JavaTagFile jdk() {
		return loadResource("jdk-tags.txt");
	}

	/**
	 * Security tags for the classes of Zenodot, with the same tags as {@link #jdk()}: a script can create its own parser and execute text that the
	 * listeners of its own parser do not see. The file is {@code zenodot-tags.txt}. If an extension module is not on the class path, its
	 * entries are listed in {@link #getWarnings()}.
	 */
	public static JavaTagFile zenodot() {
		return loadResource("zenodot-tags.txt");
	}

	private static JavaTagFile loadResource(String name) {
		try (Reader reader = new InputStreamReader(JavaTagFile.class.getResourceAsStream(name), StandardCharsets.UTF_8)) {
			return load(TagFile.read(reader));
		} catch (IOException | TagFileException e) {
			throw new IllegalStateException("Error loading " + name, e);
		}
	}

	/**
	 * The entries that are ignored because their class or member does not exist, and lines that are skipped because the file has a
	 * {@link TagFile#hasNewerVersion() newer version}, sorted by their lines
	 */
	public List<TagFileProblem> getWarnings() {
		return warnings;
	}

	@Override
	public void configure(GrammarBuilder grammar, ResolverBuilder resolver) {
		tagsByConstruct.forEach((construct, tags) -> resolver.tag(construct, tags.toArray(new String[0])));
		file.getTagInfos().forEach((tag, info) -> {
			info.getParents().forEach(parent -> resolver.tagRelation(tag, parent));
			if (!info.getDescription().isEmpty()) {
				resolver.tagDescription(tag, info.getDescription());
			}
		});
	}
}
