package dd.kms.zenodot.v2.java.api.tags;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.lang.reflect.Member;
import java.util.Set;

/**
 * A construct in the text that has tags, e.g. a call of a tagged method. The tags are the direct tags
 * (including inherited ones); use {@link Tags#getTags(Object, boolean)} for the effective tags and for the
 * tags of the declaring class.
 */
public final class TaggedConstruct
{
	private final int			start;
	private final int			end;
	private final Object		construct;
	private final Set<String>	tags;

	public TaggedConstruct(int start, int end, Object construct, Set<String> tags) {
		this.start = start;
		this.end = end;
		this.construct = construct;
		this.tags = tags;
	}

	public int getStart() {
		return start;
	}

	public int getEnd() {
		return end;
	}

	/**
	 * A {@link PackageRef}, {@link Class}, {@link java.lang.reflect.Field}, {@link java.lang.reflect.Method},
	 * {@link java.lang.reflect.Constructor} or a node class
	 */
	public Object getConstruct() {
		return construct;
	}

	public Set<String> getTags() {
		return tags;
	}

	/**
	 * For fields, methods and constructors the class that declares them, else {@code null}
	 */
	@Nullable
	public Class<?> getDeclaringClass() {
		return construct instanceof Member ? ((Member) construct).getDeclaringClass() : null;
	}

	@Override
	public String toString() {
		return construct + " " + tags + " at [" + start + ", " + end + ")";
	}
}
