package dd.kms.zenodot.v2.java.api.tags;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.util.List;
import java.util.Set;

/**
 * Called at runtime before a tagged construct is accessed or called. Throwing an exception blocks the
 * access; the evaluation then fails with a {@link dd.kms.zenodot.v2.java.api.ParseException} whose cause is
 * this exception.<br>
 * <br>
 * Limits: Zenodot only sees constructs that appear in the text. Code inside called methods and calls via
 * reflection are not covered. Tags are no security sandbox.
 */
@FunctionalInterface
public interface TagListener
{
	void beforeAccess(Access access) throws Exception;

	final class Access
	{
		private final TaggedConstruct	taggedConstruct;
		private final Tags				tags;
		@Nullable
		private final Object			instance;
		private final List<Object>		arguments;

		public Access(TaggedConstruct taggedConstruct, Tags tags, @Nullable Object instance, List<Object> arguments) {
			this.taggedConstruct = taggedConstruct;
			this.tags = tags;
			this.instance = instance;
			this.arguments = arguments;
		}

		public TaggedConstruct getTaggedConstruct() {
			return taggedConstruct;
		}

		public Object getConstruct() {
			return taggedConstruct.getConstruct();
		}

		/**
		 * The tags assigned to the construct (including inherited ones)
		 */
		public Set<String> getTags() {
			return taggedConstruct.getTags();
		}

		/**
		 * With {@code effective = true}, the tags plus all tags they belong to, directly or indirectly (see
		 * {@link Tags#getEffectiveTags(Set)}), e.g. to react to all tags that belong to "file"
		 */
		public Set<String> getTags(boolean effective) {
			return effective ? tags.getEffectiveTags(getTags()) : getTags();
		}

		/**
		 * The instance a field is read from or a method is called on, or {@code null}
		 */
		@Nullable
		public Object getInstance() {
			return instance;
		}

		public List<Object> getArguments() {
			return arguments;
		}
	}
}
