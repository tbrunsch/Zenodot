package dd.kms.zenodot.v2.core.access;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.util.*;

/**
 * General rules of a host or user for accesses, e.g. "ask for everything that is related to security, but allow reading files":
 * <pre>
 * TagRules rules = TagRules.builder()
 *     .rule("security", AccessDecision.ASK)
 *     .rule("file read", AccessDecision.ALLOW)
 *     .build();
 * </pre>
 * The rules only return a decision. The host applies it, e.g. in an {@link AccessListener}, asks the user and remembers the answers.<br>
 * <br>
 * <b>Which rule counts?</b>
 * <ul>
 *     <li>A rule also applies to all tags that belong to its tag. The most specific rule counts: if "file read" belongs to "security", then
 *         "file read" is allowed in the example.</li>
 *     <li>If an access has several tags that do not belong to each other, then the strictest decision counts. In the example, a method with the
 *         tags "file read" and "network" needs a question if "network" belongs to "security".</li>
 *     <li>If an access has a tag and also a tag this one belongs to, then only the more specific tag counts.</li>
 *     <li>An access without a matching rule is allowed.</li>
 * </ul>
 */
public final class TagRules
{
	public static Builder builder() {
		return new Builder();
	}

	private final Map<String, AccessDecision>	decisionsByTag;

	private TagRules(Map<String, AccessDecision> decisionsByTag) {
		this.decisionsByTag = new HashMap<>(decisionsByTag);
	}

	/**
	 * Applies the rules while a script is running
	 */
	public Result apply(Access access) {
		return apply(access.getUse());
	}

	/**
	 * Applies the rules to a part of a report, before the script is executed. Note that a use of the kind {@link AccessKind#REFERENCE} only
	 * names the construct, and listeners are not informed about it.
	 */
	public Result apply(ConstructUse use) {
		return apply(use.getTags(), use.getAllTags());
	}

	/**
	 * @param directTags	the tags of a construct without the tags they belong to
	 * @param tags			contains the relations between the tags
	 */
	public Result apply(Set<String> directTags, Tags tags) {
		Result result = Result.NO_RULE;
		for (String tag : removeGeneralTags(directTags, tags)) {
			for (String ruleTag : removeGeneralTags(findNearestRules(tag, tags), tags)) {
				AccessDecision decision = decisionsByTag.get(ruleTag);
				if (result == Result.NO_RULE || decision.compareTo(result.getDecision()) > 0) {
					result = new Result(decision, tag, ruleTag);
				}
			}
		}
		return result;
	}

	/**
	 * Removes the tags another one of the tags belongs to
	 */
	private static Set<String> removeGeneralTags(Set<String> tags, Tags allTags) {
		Set<String> specificTags = new LinkedHashSet<>(tags);
		for (String tag : tags) {
			specificTags.removeAll(allTags.getEffectiveTags(allTags.getParentTags(tag)));
		}
		return specificTags;
	}

	/**
	 * Returns the tags with a rule that are reached first on each way from {@code tag} to the tags it belongs to
	 */
	private Set<String> findNearestRules(String tag, Tags tags) {
		if (decisionsByTag.containsKey(tag)) {
			return Collections.singleton(tag);
		}
		Set<String> ruleTags = new LinkedHashSet<>();
		for (String parentTag : tags.getParentTags(tag)) {
			ruleTags.addAll(findNearestRules(parentTag, tags));
		}
		return ruleTags;
	}

	/**
	 * A decision and its reason
	 */
	public static final class Result
	{
		private static final Result	NO_RULE	= new Result(AccessDecision.ALLOW, null, null);

		private final AccessDecision	decision;
		@Nullable
		private final String			tag;
		@Nullable
		private final String			ruleTag;

		private Result(AccessDecision decision, @Nullable String tag, @Nullable String ruleTag) {
			this.decision = decision;
			this.tag = tag;
			this.ruleTag = ruleTag;
		}

		public AccessDecision getDecision() {
			return decision;
		}

		/**
		 * The tag of the access that caused the decision, or {@code null} if no rule matches. {@link Access#getTagAssignments()} tells where it comes from.
		 */
		@Nullable
		public String getTag() {
			return tag;
		}

		/**
		 * The tag of the rule that caused the decision, or {@code null} if no rule matches. It is {@link #getTag()} or a tag this one belongs to.
		 */
		@Nullable
		public String getRuleTag() {
			return ruleTag;
		}

		@Override
		public String toString() {
			return decision + (tag == null ? " (no rule)" : " because of \"" + tag + "\"" + (tag.equals(ruleTag) ? "" : " (rule for \"" + ruleTag + "\")"));
		}
	}

	public static final class Builder
	{
		private final Map<String, AccessDecision>	decisionsByTag	= new HashMap<>();

		private Builder() {}

		/**
		 * Sets the decision for a tag and all tags that belong to it. A later rule for the same tag replaces an earlier one, e.g. a rule of the
		 * user one of the application.
		 */
		public Builder rule(String tag, AccessDecision decision) {
			decisionsByTag.put(tag, Objects.requireNonNull(decision));
			return this;
		}

		public TagRules build() {
			return new TagRules(decisionsByTag);
		}
	}
}
