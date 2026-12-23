package dd.kms.zenodot.v2.core.access;

import java.util.Set;

/**
 * A use of a construct in the text, e.g. a call of a method, with the construct's tags. The tags are the direct
 * tags (including inherited ones); use {@link Tags#getEffectiveTags(Set)} for the tags they belong to.
 */
public final class ConstructUse
{
	private final int			start;
	private final int			end;
	private final Object		construct;
	private final AccessKind	kind;
	private final Set<String>	tags;

	public ConstructUse(int start, int end, Object construct, AccessKind kind, Set<String> tags) {
		this.start = start;
		this.end = end;
		this.construct = construct;
		this.kind = kind;
		this.tags = tags;
	}

	public int getStart() {
		return start;
	}

	public int getEnd() {
		return end;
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
	 * The direct tags of the construct, possibly empty
	 */
	public Set<String> getTags() {
		return tags;
	}

	@Override
	public String toString() {
		return construct + " " + tags + " at [" + start + ", " + end + ")";
	}
}
