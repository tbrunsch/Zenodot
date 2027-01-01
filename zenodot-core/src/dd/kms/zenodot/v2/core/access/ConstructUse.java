package dd.kms.zenodot.v2.core.access;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parser.TextPosition;

import java.util.List;
import java.util.Set;

/**
 * A use of a construct in the text, e.g. a call of a method, with the construct's tags
 */
public final class ConstructUse
{
	private final String		text;
	private final Node			node;
	private final Node			expression;
	private final Object		construct;
	private final AccessKind	kind;
	private final Tags			tags;
	@Nullable
	private final Class<?>		targetClass;
	private final Set<String>	directTags;

	/**
	 * Uses are created by languages.
	 *
	 * @param text			the whole text
	 * @param node			the part of the text that names the construct, e.g. {@code delete} in {@code file.delete()}
	 * @param expression	the whole expression that uses the construct, e.g. {@code file.delete()}. It can be the same as {@code node}.
	 * @param tags			the tags of all constructs
	 * @param targetClass	the class of the object the construct is accessed on, or {@code null}, see {@link Tags#getTags(Object, Class, boolean)}
	 * @param directTags	the direct tags of the construct. They can be looked up in {@code tags}, but a language can cache them.
	 */
	public ConstructUse(String text, Node node, Node expression, Object construct, AccessKind kind, Tags tags, @Nullable Class<?> targetClass, Set<String> directTags) {
		this.text = text;
		this.node = node;
		this.expression = expression;
		this.construct = construct;
		this.kind = kind;
		this.tags = tags;
		this.targetClass = targetClass;
		this.directTags = directTags;
	}

	/**
	 * The start of the part of the text that names the construct, e.g. to mark it in an editor
	 */
	public int getStart() {
		return node.getStart();
	}

	public int getEnd() {
		return node.getEnd();
	}

	/**
	 * Line and column of {@link #getStart()}
	 */
	public TextPosition getTextPosition() {
		return TextPosition.of(text, getStart());
	}

	/**
	 * The whole expression that uses the construct as it is written in the text, e.g. {@code file.delete()} or {@code File::delete}. An
	 * application can show it to the user.
	 */
	public String getExpression() {
		return text.substring(expression.getStart(), expression.getEnd());
	}

	/**
	 * What the language lets a script access, e.g. a class, field, method or constructor in Java, or a function
	 * name in a DSL
	 */
	public Object getConstruct() {
		return construct;
	}

	public AccessKind getKind() {
		return kind;
	}

	/**
	 * The direct tags of the construct (including inherited ones), possibly empty
	 */
	public Set<String> getTags() {
		return directTags;
	}

	/**
	 * With {@code effective = true}, the tags plus all tags they belong to, directly or indirectly (see
	 * {@link Tags#getEffectiveTags(Set)}), e.g. to react to all tags that belong to "file"
	 */
	public Set<String> getTags(boolean effective) {
		return effective ? tags.getEffectiveTags(directTags) : directTags;
	}

	/**
	 * The tags of all constructs
	 */
	Tags getAllTags() {
		return tags;
	}

	/**
	 * Why the construct has its tags: what they have been assigned to, their descriptions and the tags they belong to. They are determined
	 * by this call, so an access nobody asks for costs nothing.
	 */
	public List<TagAssignment> getTagAssignments() {
		return tags.getTagAssignments(construct, targetClass);
	}

	@Override
	public String toString() {
		return construct + " " + directTags + " at [" + getStart() + ", " + getEnd() + ")";
	}
}
