package dd.kms.zenodot.v2.core.access;

import java.util.Set;

/**
 * Why an access has a tag: the tag and the construct it has been assigned to. That is not always the accessed construct, e.g. if a method
 * overrides the tagged one. Helps to explain to a developer or in a log file why a listener has reacted.
 */
public final class TagAssignment
{
	private final String		tag;
	private final Object		construct;
	private final String		description;
	private final Set<String>	parentTags;

	TagAssignment(String tag, Object construct, String description, Set<String> parentTags) {
		this.tag = tag;
		this.construct = construct;
		this.description = description;
		this.parentTags = parentTags;
	}

	public String getTag() {
		return tag;
	}

	/**
	 * What the tag has been assigned to, exactly as it was specified, e.g. by an entry of a {@link TagFile}
	 */
	public Object getConstruct() {
		return construct;
	}

	/**
	 * The description of the tag, or an empty string if there is none
	 */
	public String getDescription() {
		return description;
	}

	/**
	 * All tags the tag belongs to, directly or indirectly
	 */
	public Set<String> getParentTags() {
		return parentTags;
	}

	@Override
	public String toString() {
		return tag
			+ (description.isEmpty() ? "" : " (" + description + ")")
			+ ", assigned to " + construct
			+ (parentTags.isEmpty() ? "" : ", belongs to " + String.join(", ", parentTags));
	}
}
