package dd.kms.zenodot.v2.tagfiles;

import dd.kms.zenodot.v2.core.access.TagFile;
import dd.kms.zenodot.v2.core.access.TagFileException;
import dd.kms.zenodot.v2.core.access.TagFileProblem;
import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.java.api.ResolverBuilder;
import dd.kms.zenodot.v2.java.api.ZenodotExtension;
import dd.kms.zenodot.v2.java.api.tags.PackagePattern;
import dd.kms.zenodot.v2.java.syntax.nodes.SynchronizedNode;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A {@link TagFile} with the following entries. Each has one or more tags, except for known packages.
 * <table>
 *     <caption>Entries</caption>
 *     <tr><td>{@code @method com.example.Channel#rename(java.lang.String); tag}</td><td>a method</td></tr>
 *     <tr><td>{@code @method com.example.Channel#rename(*); tag}</td><td>all methods with this name</td></tr>
 *     <tr><td>{@code @field com.example.Channel#unit; tag}</td><td>a field</td></tr>
 *     <tr><td>{@code @constructor com.example.Channel(java.lang.String); tag}</td><td>a constructor</td></tr>
 *     <tr><td>{@code @constructor com.example.Channel(*); tag}</td><td>all constructors</td></tr>
 *     <tr><td>{@code @membersOf com.example.Channel; tag}</td><td>all fields, methods and constructors</td></tr>
 *     <tr><td>{@code @class com.example.Channel; tag}</td><td>the class itself, but not its members</td></tr>
 *     <tr><td>{@code @syntaxNode com.example.PowerNode; tag}</td><td>syntax of an extension, described by the class of its node</td></tr>
 *     <tr><td>{@code @synchronized tag}</td><td>{@code synchronized} statements</td></tr>
 *     <tr><td>{@code @knownPackage com.example}</td><td>a package somebody has looked at, see
 *     {@link dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder#knownPackage(String)}</td></tr>
 *     <tr><td>{@code @knownPackage com.example.**}</td><td>the same with all subpackages</td></tr>
 * </table>
 * Class names are always qualified, also in parameter lists. Member classes are separated by {@code .} or {@code $}. Parameter types are
 * written without type arguments; a type variable such as {@code T} is replaced by its bound, usually {@code java.lang.Object}.<br>
 * <br>
 * Which accesses an entry refers to is described in {@link dd.kms.zenodot.v2.java.api.tags.ClassMembers}.<br>
 * <br>
 * Loading the file loads the classes, but does not initialize them. Entries whose class or member does not exist are ignored and
 * reported by {@link #getWarnings()}. Check the warnings: an access to such a construct is not noticed. Comments after the entries are an error.
 */
public final class JavaTagFile implements ZenodotExtension
{
	private final TagFile					file;
	private final Map<Object, Set<String>>	tagsByConstruct;
	private final List<PackagePattern>		knownPackages;
	private final List<TagFileProblem>		warnings;

	private JavaTagFile(TagFile file, Map<Object, Set<String>> tagsByConstruct, List<PackagePattern> knownPackages, List<TagFileProblem> warnings) {
		this.file = file;
		this.tagsByConstruct = Collections.unmodifiableMap(tagsByConstruct);
		this.knownPackages = Collections.unmodifiableList(knownPackages);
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
	 * @throws TagFileException if an entry does not have one of the forms described above
	 */
	public static JavaTagFile load(TagFile file) throws TagFileException {
		EntryLoader loader = new EntryLoader();
		List<TagFileProblem> warnings = new ArrayList<>(file.process(loader.getHandlers()));
		warnings.addAll(loader.warnings);
		warnings.sort(Comparator.comparingInt(TagFileProblem::getLine));
		return new JavaTagFile(file, loader.tagsByConstruct, loader.knownPackages, warnings);
	}

	/**
	 * Security tags for the public API of the {@code java.*} modules of Java 8 to 25, e.g. "file modification" for
	 * {@code Files.write}. The common parent of the tags for calls that can do harm or reveal data is "security". The tags are described in the
	 * file {@code jdk-tags.txt}. Which members exist depends on the version of Java, so
	 * {@link #getWarnings()} is usually not empty.<br>
	 * <br>
	 * The file names what is known to be dangerous. This helps to ask a user before an access, but it is only
	 * one layer of protection: other libraries are missing, and so are members nobody has thought of. The packages of these modules are declared as known. So all
	 * accesses to other packages have the tag "unknown package", which does not belong to "security".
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
	 * The entries that are ignored because their class or member does not exist, and those that are skipped because the file has a
	 * newer version (see {@link TagFile#process(Map)}), sorted by their lines
	 */
	public List<TagFileProblem> getWarnings() {
		return warnings;
	}

	@Override
	public void configure(GrammarBuilder grammar, ResolverBuilder resolver) {
		tagsByConstruct.forEach((construct, tags) -> resolver.tag(construct, tags.toArray(new String[0])));
		knownPackages.forEach(knownPackage -> resolver.knownPackage(knownPackage.toString()));
		file.getTagInfos().forEach((tag, info) -> {
			info.getParents().forEach(parent -> resolver.tagRelation(tag, parent));
			if (!info.getDescription().isEmpty()) {
				resolver.tagDescription(tag, info.getDescription());
			}
		});
	}

	private static final class EntryLoader
	{
		private final Map<Object, Set<String>>	tagsByConstruct	= new LinkedHashMap<>();
		private final List<PackagePattern>		knownPackages	= new ArrayList<>();
		private final Map<String, Integer>		linesByEntry	= new HashMap<>();
		private final List<TagFileProblem>		warnings		= new ArrayList<>();

		Map<String, TagFile.EntryHandler> getHandlers() {
			Map<String, TagFile.EntryHandler> handlers = new HashMap<>();
			handlers.put("method",			entry -> addConstruct(entry, ConstructParser::parseMethod));
			handlers.put("field",			entry -> addConstruct(entry, ConstructParser::parseField));
			handlers.put("constructor",		entry -> addConstruct(entry, ConstructParser::parseConstructor));
			handlers.put("membersOf",		entry -> addConstruct(entry, ConstructParser::parseMembersOf));
			handlers.put("class",			entry -> addConstruct(entry, ConstructParser::parseClass));
			handlers.put("syntaxNode",		entry -> addConstruct(entry, ConstructParser::parseNodeClass));
			handlers.put("synchronized",	this::addSynchronized);
			handlers.put("knownPackage",	this::addKnownPackage);
			return handlers;
		}

		private void addConstruct(TagFile.Entry entry, ConstructFinder finder) throws TagFileException {
			entry.expectNoComment();
			entry.expectParameters(entry.getKeyword(), "tags");
			Set<String> tags = entry.getTags(1);
			String text = entry.getParameters().get(0).replaceAll("\\s*([(),])\\s*", "$1");
			checkIsNew(entry, "@" + entry.getKeyword() + " " + text);
			try {
				addTags(finder.find(text), tags);
			} catch (ConstructParser.InvalidConstructException e) {
				throw entry.createException(e.getMessage());
			} catch (ConstructParser.UnknownConstructException e) {
				warnings.add(new TagFileProblem(entry.getLine(), e.getMessage()));
			}
		}

		private void addSynchronized(TagFile.Entry entry) throws TagFileException {
			entry.expectNoComment();
			entry.expectParameters("tags");
			checkIsNew(entry, "@" + entry.getKeyword());
			addTags(SynchronizedNode.class, entry.getTags(0));
		}

		private void addKnownPackage(TagFile.Entry entry) throws TagFileException {
			entry.expectNoComment();
			entry.expectParameters("package");
			String text = entry.getParameters().get(0);
			checkIsNew(entry, "@" + entry.getKeyword() + " " + text);
			try {
				knownPackages.add(PackagePattern.parse(text));
			} catch (IllegalArgumentException e) {
				throw entry.createException(e.getMessage());
			}
		}

		private void addTags(Object construct, Set<String> tags) {
			tagsByConstruct.computeIfAbsent(construct, c -> new LinkedHashSet<>()).addAll(tags);
		}

		private void checkIsNew(TagFile.Entry entry, String text) throws TagFileException {
			Integer previousLine = linesByEntry.putIfAbsent(text, entry.getLine());
			if (previousLine != null) {
				throw entry.createException("'" + text + "' already occurs in line " + previousLine);
			}
		}
	}

	@FunctionalInterface
	private interface ConstructFinder
	{
		Object find(String text) throws ConstructParser.InvalidConstructException, ConstructParser.UnknownConstructException;
	}
}
