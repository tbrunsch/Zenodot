package dd.kms.zenodot.v2.core.access;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.util.List;
import java.util.Set;

/**
 * An access to a construct at runtime: the use of the construct in the text plus the instance and the arguments
 * of the access. Passed to an {@link AccessListener}.
 */
public final class Access
{
	private final ConstructUse	use;
	@Nullable
	private final Object		instance;
	private final List<Object>	arguments;

	public Access(ConstructUse use, @Nullable Object instance, List<Object> arguments) {
		this.use = use;
		this.instance = instance;
		this.arguments = arguments;
	}

	public ConstructUse getUse() {
		return use;
	}

	public Object getConstruct() {
		return use.getConstruct();
	}

	public AccessKind getKind() {
		return use.getKind();
	}

	/**
	 * The tags assigned to the construct (including inherited ones), possibly empty
	 */
	public Set<String> getTags() {
		return use.getTags();
	}

	/**
	 * With {@code effective = true}, the tags plus all tags they belong to, directly or indirectly (see
	 * {@link Tags#getEffectiveTags(Set)}), e.g. to react to all tags that belong to "file"
	 */
	public Set<String> getTags(boolean effective) {
		return use.getTags(effective);
	}

	/**
	 * Why the construct has its tags, see {@link ConstructUse#getTagAssignments()}
	 */
	public List<TagAssignment> getTagAssignments() {
		return use.getTagAssignments();
	}

	/**
	 * The whole expression as it is written in the text, e.g. {@code file.delete()}, see {@link ConstructUse#getExpression()}
	 */
	public String getExpression() {
		return use.getExpression();
	}

	/**
	 * The instance a field is read from or a method is called on, or {@code null}
	 */
	@Nullable
	public Object getInstance() {
		return instance;
	}

	/**
	 * The arguments of a call, or the value that is written
	 */
	public List<Object> getArguments() {
		return arguments;
	}

	@Override
	public String toString() {
		return use.toString();
	}
}
