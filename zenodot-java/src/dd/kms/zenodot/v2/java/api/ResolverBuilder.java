package dd.kms.zenodot.v2.java.api;

import dd.kms.zenodot.v2.core.access.AccessListener;
import dd.kms.zenodot.v2.core.access.AccessTargetProvider;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.java.api.completion.CompletionProvider;
import dd.kms.zenodot.v2.java.api.completion.StringLiteralCompletionProvider;
import dd.kms.zenodot.v2.java.api.eval.NodeHandler;

import java.lang.reflect.Executable;

/**
 * Collects the semantic parts of extensions: node handlers, completion providers, tags and access listeners.
 * The grammar part is configured with a {@link dd.kms.zenodot.v2.core.grammar.GrammarBuilder}.
 */
public interface ResolverBuilder
{
	/**
	 * Registers the handler for nodes of class {@code nodeClass}. A handler registered earlier for that class
	 * is replaced; get it first with {@link #getHandler(Class)} to delegate to it.
	 */
	<N extends Node> ResolverBuilder handler(Class<N> nodeClass, NodeHandler<? super N> handler);

	/**
	 * Returns the handler registered for nodes of class {@code nodeClass}, or {@code null} if there is none. Handlers of extensions
	 * that are configured later are not known yet.
	 */
	@Nullable
	<N extends Node> NodeHandler<? super N> getHandler(Class<N> nodeClass);

	/**
	 * Adds a completion provider for nodes of class {@code nodeClass}. Completions of all providers of a
	 * class are merged.
	 */
	<N extends Node> ResolverBuilder completionProvider(Class<N> nodeClass, CompletionProvider<? super N> provider);

	/**
	 * Adds a completion provider for string literals passed as argument {@code parameterIndex} of
	 * {@code executable}
	 */
	ResolverBuilder stringLiteralCompletionProvider(Executable executable, int parameterIndex, StringLiteralCompletionProvider provider);

	/**
	 * Assigns tags to a construct: a {@link dd.kms.zenodot.v2.java.api.tags.PackageRef}, a class, a field, a
	 * method, a constructor, a node class or {@link dd.kms.zenodot.v2.java.api.tags.ClassMembers}
	 */
	ResolverBuilder tag(Object construct, String... tags);

	/**
	 * Declares that {@code tag} belongs to {@code parentTag}. Tags may be introduced by other modules.
	 * A tag may belong to several tags. If all relations together are circular, creating a parser with the settings throws an
	 * {@link IllegalArgumentException}.
	 */
	ResolverBuilder tagRelation(String tag, String parentTag);

	/**
	 * Describes a tag for developers and log files, e.g. "Changes channels". See
	 * {@link dd.kms.zenodot.v2.core.access.TagAssignment#getDescription()}.
	 */
	ResolverBuilder tagDescription(String tag, String description);

	/**
	 * Declares a package as known, e.g. the one of the classes an extension offers to scripts. See
	 * {@link dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder#knownPackage(String)}.
	 */
	ResolverBuilder knownPackage(String packagePattern);

	/**
	 * Registers what calls of a method or constructor, or accesses to another construct, cause depending on their arguments:
	 * <pre>
	 * accessTargets(App.class.getMethod("create", Class.class), call -&gt; Collections.singletonList(AccessTarget.call(call.getArgument(0))))
	 * </pre>
	 * With it, {@code app.create(Label.class)} is also an access to {@code Label} with the tags of that class. Like a tag, the provider also applies to
	 * overriding methods, and {@code construct} can be {@link dd.kms.zenodot.v2.java.api.tags.ClassMembers}. In a report, only class literals and constant
	 * expressions are known. For other values, the target is a {@link dd.kms.zenodot.v2.core.access.UnknownTarget}.
	 */
	ResolverBuilder accessTargets(Object construct, AccessTargetProvider provider);

	/**
	 * Adds a listener that is informed at runtime before the script accesses a construct, tagged or not
	 */
	ResolverBuilder accessListener(AccessListener listener);
}
