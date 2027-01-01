package dd.kms.zenodot.v2.java.impl.interpreter;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.ListMultimap;
import dd.kms.zenodot.v2.core.access.AccessCall;
import dd.kms.zenodot.v2.core.access.AccessListener;
import dd.kms.zenodot.v2.core.access.AccessTarget;
import dd.kms.zenodot.v2.core.access.AccessTargetProvider;
import dd.kms.zenodot.v2.core.access.AccessTargets;
import dd.kms.zenodot.v2.core.access.Tags;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.grammar.Grammar;
import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.java.api.ResolverBuilder;
import dd.kms.zenodot.v2.java.api.ZenodotExtension;
import dd.kms.zenodot.v2.java.api.completion.CompletionProvider;
import dd.kms.zenodot.v2.java.api.completion.StringLiteralCompletionProvider;
import dd.kms.zenodot.v2.java.api.eval.NodeHandler;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.tags.JavaConstructs;
import dd.kms.zenodot.v2.java.api.tags.PackagePattern;
import dd.kms.zenodot.v2.java.api.tags.PackageRef;
import dd.kms.zenodot.v2.java.common.ReflectionUtils;
import dd.kms.zenodot.v2.java.impl.utils.ClassUtils;
import dd.kms.zenodot.v2.java.syntax.JavaGrammar;
import dd.kms.zenodot.v2.java.syntax.nodes.SynchronizedNode;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The grammar and the semantic configuration (handlers, completion providers, tags) of a parser. Created
 * once per {@link ParserSettings} from the Java defaults and the extensions, see
 * {@link ParserSettings#getConfiguration()}.
 */
public final class ResolverConfiguration implements ResolverBuilder
{
	/**
	 * Class names in scripts are arbitrary, so the cache must not grow without limit
	 */
	private static final int	MAX_NUM_CACHED_CLASSES	= 10_000;

	private final Map<Class<? extends Node>, NodeHandler<?>>						handlers					= new HashMap<>();
	private final ListMultimap<Class<? extends Node>, CompletionProvider<?>>		completionProviders			= ArrayListMultimap.create();
	private final ListMultimap<StringLiteralKey, StringLiteralCompletionProvider>	stringLiteralProviders		= ArrayListMultimap.create();
	private final Tags.Builder														tagsBuilder					= Tags.builder().inheritance(TagInheritance::getAncestors);
	private final AccessTargets.Builder												accessTargetsBuilder		= AccessTargets.builder().inheritance(TagInheritance::getAncestors);
	private final List<AccessListener>												accessListeners				= new ArrayList<>();
	private final KnownPackages														knownPackages				= new KnownPackages();

	/**
	 * The node classes the Java handlers are registered for. Nodes whose handler is registered for another class
	 * belong to extensions and are reported as constructs (see {@link #isExtensionNodeClass(Class)}).
	 */
	private final Set<Class<? extends Node>>					javaNodeClasses;
	private final Map<Class<? extends Node>, Boolean>			extensionNodeClasses	= new ConcurrentHashMap<>();

	/**
	 * The classes by qualified name, empty if there is none. Without it, each run searches the class path for every simple
	 * name in all packages imported on demand.
	 */
	private final Map<String, Optional<Class<?>>>				classesByName			= new ConcurrentHashMap<>();

	private final Grammar		grammar;
	private final Tags			tags;
	private final AccessTargets	accessTargets;
	private boolean				frozen;

	public ResolverConfiguration(ParserSettings settings) {
		GrammarBuilder grammarBuilder = JavaGrammar.builder();
		JavaHandlers.register(this);
		ReflectionTargets.register(this);
		javaNodeClasses = new HashSet<>(handlers.keySet());
		for (ZenodotExtension extension : settings.getExtensions()) {
			extension.configure(grammarBuilder, this);
		}
		grammar = grammarBuilder.build();
		if (settings.isReportUnknownPackages()) {
			tagsBuilder.rule(JavaConstructs.UNKNOWN_PACKAGE_TAG, this::findUnknownPackage);
		}
		tags = tagsBuilder.build();
		accessTargets = accessTargetsBuilder.generalProvider(ResolverConfiguration::getCreatedClass).build();
		frozen = true;
	}

	public Grammar getGrammar() {
		return grammar;
	}

	public Tags getTags() {
		return tags;
	}

	/**
	 * The host has registered the extension itself, so its syntax is known
	 */
	@Nullable
	private PackageRef findUnknownPackage(Object construct) {
		boolean isSyntax = construct == SynchronizedNode.class
			|| construct instanceof Class && Node.class.isAssignableFrom((Class<?>) construct) && isExtensionNodeClass(((Class<?>) construct).asSubclass(Node.class));
		return isSyntax ? null : knownPackages.findUnknownPackage(construct);
	}

	AccessTargets getAccessTargets() {
		return accessTargets;
	}

	/**
	 * Calling a constructor is also an access to the class. So a tag on the class applies to the creation of objects, without an exception to the
	 * rule that members do not have the tags of their class.
	 */
	private static List<AccessTarget> getCreatedClass(AccessCall call) {
		return call.getConstruct() instanceof Constructor
			? Collections.singletonList(AccessTarget.call(((Constructor<?>) call.getConstruct()).getDeclaringClass()))
			: Collections.emptyList();
	}

	@Nullable
	Class<?> findClass(String className) {
		if (classesByName.size() > MAX_NUM_CACHED_CLASSES) {
			classesByName.clear();
		}
		return classesByName.computeIfAbsent(className, name -> Optional.ofNullable(ClassUtils.getClassUnchecked(name))).orElse(null);
	}

	List<AccessListener> getAccessListeners() {
		return accessListeners;
	}

	@Nullable
	@SuppressWarnings("unchecked")
	<N extends Node> NodeHandler<N> findHandler(Class<?> nodeClass) {
		Class<?> handledClass = findHandledClass(nodeClass);
		return handledClass == null ? null : (NodeHandler<N>) handlers.get(handledClass);
	}

	/**
	 * The class a handler is registered for: {@code nodeClass} or its nearest superclass with a handler
	 */
	@Nullable
	private Class<?> findHandledClass(Class<?> nodeClass) {
		for (Class<?> clazz = nodeClass; clazz != null && Node.class.isAssignableFrom(clazz); clazz = clazz.getSuperclass()) {
			if (handlers.containsKey(clazz)) {
				return clazz;
			}
		}
		return null;
	}

	/**
	 * Returns true if nodes of this class are evaluated by the handler of an extension for a node class that is no
	 * Java node class. A handler of an extension that replaces a Java handler does not count: the node is still Java
	 * syntax.
	 */
	boolean isExtensionNodeClass(Class<? extends Node> nodeClass) {
		return extensionNodeClasses.computeIfAbsent(nodeClass, c -> {
			Class<?> handledClass = findHandledClass(c);
			return handledClass != null && !javaNodeClasses.contains(handledClass);
		});
	}

	List<CompletionProvider<?>> findCompletionProviders(Class<?> nodeClass) {
		List<CompletionProvider<?>> providers = new ArrayList<>();
		for (Class<?> clazz = nodeClass; clazz != null && Node.class.isAssignableFrom(clazz); clazz = clazz.getSuperclass()) {
			providers.addAll(completionProviders.get((Class<? extends Node>) clazz));
		}
		return providers;
	}

	boolean hasCompletionProvider(Class<?> nodeClass) {
		return !findCompletionProviders(nodeClass).isEmpty();
	}

	/**
	 * Returns the providers registered for {@code executable} or for an executable it overrides, e.g. for
	 * {@code Path.resolve(String)} when the implementation of a concrete file system is called
	 */
	List<StringLiteralCompletionProvider> getStringLiteralCompletionProviders(Executable executable, int parameterIndex) {
		List<StringLiteralCompletionProvider> providers = new ArrayList<>();
		for (Map.Entry<StringLiteralKey, StringLiteralCompletionProvider> entry : stringLiteralProviders.entries()) {
			StringLiteralKey key = entry.getKey();
			if (key.parameterIndex == parameterIndex && (key.executable.equals(executable) || ReflectionUtils.isOverriddenBy(key.executable, executable))) {
				providers.add(entry.getValue());
			}
		}
		return providers;
	}

	/*
	 * ResolverBuilder
	 */
	@Override
	public <N extends Node> ResolverBuilder handler(Class<N> nodeClass, NodeHandler<? super N> handler) {
		checkNotFrozen();
		handlers.put(nodeClass, handler);
		return this;
	}

	@Override
	@Nullable
	@SuppressWarnings("unchecked")
	public <N extends Node> NodeHandler<? super N> getHandler(Class<N> nodeClass) {
		return (NodeHandler<? super N>) handlers.get(nodeClass);
	}

	@Override
	public <N extends Node> ResolverBuilder completionProvider(Class<N> nodeClass, CompletionProvider<? super N> provider) {
		checkNotFrozen();
		completionProviders.put(nodeClass, provider);
		return this;
	}

	@Override
	public ResolverBuilder stringLiteralCompletionProvider(Executable executable, int parameterIndex, StringLiteralCompletionProvider provider) {
		checkNotFrozen();
		stringLiteralProviders.put(new StringLiteralKey(executable, parameterIndex), provider);
		return this;
	}

	@Override
	public ResolverBuilder tag(Object construct, String... tags) {
		checkNotFrozen();
		tagsBuilder.tag(construct, tags);
		return this;
	}

	@Override
	public ResolverBuilder tagRelation(String tag, String parentTag) {
		checkNotFrozen();
		tagsBuilder.relation(tag, parentTag);
		return this;
	}

	@Override
	public ResolverBuilder tagDescription(String tag, String description) {
		checkNotFrozen();
		tagsBuilder.description(tag, description);
		return this;
	}

	@Override
	public ResolverBuilder knownPackage(String packagePattern) {
		checkNotFrozen();
		knownPackages.add(PackagePattern.parse(packagePattern));
		return this;
	}

	@Override
	public ResolverBuilder accessTargets(Object construct, AccessTargetProvider provider) {
		checkNotFrozen();
		accessTargetsBuilder.provider(construct, provider);
		return this;
	}

	@Override
	public ResolverBuilder accessListener(AccessListener listener) {
		checkNotFrozen();
		accessListeners.add(listener);
		return this;
	}

	private void checkNotFrozen() {
		if (frozen) {
			throw new IllegalStateException("The configuration cannot be changed after it has been created");
		}
	}

	private static final class StringLiteralKey
	{
		private final Executable	executable;
		private final int			parameterIndex;

		StringLiteralKey(Executable executable, int parameterIndex) {
			this.executable = executable;
			this.parameterIndex = parameterIndex;
		}

		@Override
		public boolean equals(Object o) {
			if (!(o instanceof StringLiteralKey)) {
				return false;
			}
			StringLiteralKey that = (StringLiteralKey) o;
			return parameterIndex == that.parameterIndex && executable.equals(that.executable);
		}

		@Override
		public int hashCode() {
			return Objects.hash(executable, parameterIndex);
		}
	}
}
