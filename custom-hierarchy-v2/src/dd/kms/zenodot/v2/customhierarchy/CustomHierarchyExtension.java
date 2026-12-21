package dd.kms.zenodot.v2.customhierarchy;

import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.customhierarchy.impl.CustomHierarchyHandlers;
import dd.kms.zenodot.v2.customhierarchy.impl.CustomHierarchyParselet;
import dd.kms.zenodot.v2.java.api.ResolverBuilder;
import dd.kms.zenodot.v2.java.api.ZenodotExtension;

/**
 * Makes the nodes of a custom hierarchy accessible in expressions, e.g. {@code [Excel Importer#Activity].dataType}.
 * The value of such a reference is the user object of the referenced node. Add the extension with
 * {@link dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder#extension}.<br>
 * <br>
 * The default characters are {@code [}, {@code #} and {@code ]}. Java gives {@code [} no meaning at the start of
 * an expression, so there is no conflict. If {@code {} is configured as opening character, then a {@code {} at
 * the start of a statement is still a block; a hierarchy reference there must be put in parentheses.
 */
public final class CustomHierarchyExtension implements ZenodotExtension
{
	public static CustomHierarchyExtension create(ObjectTreeNode root) {
		return new CustomHierarchyExtension(root, '[', '#', ']');
	}

	private final ObjectTreeNode	root;
	private final char				hierarchyBegin;
	private final char				hierarchySeparator;
	private final char				hierarchyEnd;

	private CustomHierarchyExtension(ObjectTreeNode root, char hierarchyBegin, char hierarchySeparator, char hierarchyEnd) {
		this.root = root;
		this.hierarchyBegin = hierarchyBegin;
		this.hierarchySeparator = hierarchySeparator;
		this.hierarchyEnd = hierarchyEnd;
	}

	/**
	 * Returns an extension with other characters for the begin of a reference, the separator of the levels
	 * and the end of a reference
	 */
	public CustomHierarchyExtension hierarchyCharacters(char hierarchyBegin, char hierarchySeparator, char hierarchyEnd) {
		return new CustomHierarchyExtension(root, hierarchyBegin, hierarchySeparator, hierarchyEnd);
	}

	@Override
	public void configure(GrammarBuilder grammar, ResolverBuilder resolver) {
		grammar.prefix(String.valueOf(hierarchyBegin), new CustomHierarchyParselet(hierarchySeparator, hierarchyEnd));
		CustomHierarchyHandlers.register(resolver, root);
	}
}
