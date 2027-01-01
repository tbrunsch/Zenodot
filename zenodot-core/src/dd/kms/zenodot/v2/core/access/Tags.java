package dd.kms.zenodot.v2.core.access;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Tags assigned to constructs and relations between tags.<br>
 * <br>
 * <b>Constructs</b> are whatever a language lets a script access, e.g. classes, fields and methods in Java or
 * function names in a DSL. They are compared with {@code equals}.<br>
 * <b>Inheritance:</b> A language may let a construct inherit the tags of other constructs (see
 * {@link Builder#inheritance(BiFunction)}). In Java, a tag on a method also applies to all methods overriding it,
 * and a tag on a class to its subclasses.<br>
 * <b>Relations:</b> A tag can belong to other tags (e.g. "file modification" belongs to "file"). The effective
 * tags of a construct are its tags plus all tags they belong to, directly or indirectly. A tag can belong to several
 * tags, but not to itself, neither directly nor through other tags.
 */
public final class Tags
{
	public static final Tags	NONE	= builder().build();

	public static Builder builder() {
		return new Builder();
	}

	private final Map<Object, Set<String>>								tagsByConstruct;
	private final Map<String, Function<Object, ?>>						rulesByTag;
	private final Map<String, Set<String>>								parentTagsByTag;
	private final Map<String, String>									descriptions;
	private final BiFunction<Object, Class<?>, ? extends Collection<?>>	inheritance;

	private Tags(Map<Object, Set<String>> tagsByConstruct, Map<String, Function<Object, ?>> rulesByTag, Map<String, Set<String>> parentTagsByTag, Map<String, String> descriptions, BiFunction<Object, Class<?>, ? extends Collection<?>> inheritance) {
		this.tagsByConstruct = copy(tagsByConstruct);
		this.rulesByTag = new LinkedHashMap<>(rulesByTag);
		this.parentTagsByTag = copy(parentTagsByTag);
		this.descriptions = new HashMap<>(descriptions);
		List<String> cycle = findCycle(parentTagsByTag);
		if (!cycle.isEmpty()) {
			throw new IllegalArgumentException(describeCycle(cycle));
		}
		this.inheritance = inheritance;
	}

	/**
	 * Returns tags of which each belongs to the next one, with the first one repeated at the end, or an empty list if
	 * there is no circular relation
	 */
	static List<String> findCycle(Map<String, Set<String>> parentTagsByTag) {
		Set<String> tagsWithoutCycle = new HashSet<>();
		for (String tag : parentTagsByTag.keySet()) {
			List<String> cycle = findCycle(tag, parentTagsByTag, new ArrayList<>(), tagsWithoutCycle);
			if (!cycle.isEmpty()) {
				return cycle;
			}
		}
		return Collections.emptyList();
	}

	/**
	 * @param path	the tags that lead to {@code tag}
	 */
	private static List<String> findCycle(String tag, Map<String, Set<String>> parentTagsByTag, List<String> path, Set<String> tagsWithoutCycle) {
		int index = path.indexOf(tag);
		path.add(tag);
		if (index >= 0) {
			return new ArrayList<>(path.subList(index, path.size()));
		}
		if (!tagsWithoutCycle.contains(tag)) {
			for (String parentTag : parentTagsByTag.getOrDefault(tag, Collections.emptySet())) {
				List<String> cycle = findCycle(parentTag, parentTagsByTag, path, tagsWithoutCycle);
				if (!cycle.isEmpty()) {
					return cycle;
				}
			}
			tagsWithoutCycle.add(tag);
		}
		path.remove(path.size() - 1);
		return Collections.emptyList();
	}

	static String describeCycle(List<String> cycle) {
		return "Circular tag relation: " + String.join(" -> ", cycle);
	}

	private static <K> Map<K, Set<String>> copy(Map<K, Set<String>> map) {
		Map<K, Set<String>> copy = new HashMap<>();
		map.forEach((key, values) -> copy.put(key, unmodifiableCopy(values)));
		return copy;
	}

	private static Set<String> unmodifiableCopy(Set<String> tags) {
		return tags.isEmpty() ? Collections.emptySet() : Collections.unmodifiableSet(new LinkedHashSet<>(tags));
	}

	/**
	 * Returns true if no construct has a tag
	 */
	public boolean isEmpty() {
		return tagsByConstruct.isEmpty() && rulesByTag.isEmpty();
	}

	/**
	 * Like {@link #getTags(Object, Class, boolean)} for a construct that is not accessed on an object, or if its class is not known
	 *
	 * @param effective	if true, the tags the tags belong to are added
	 */
	public Set<String> getTags(Object construct, boolean effective) {
		return getTags(construct, null, effective);
	}

	/**
	 * Returns the tags of a construct including inherited ones (see class comment)
	 *
	 * @param targetClass	the class of the object the construct is accessed on, or {@code null}. Which tags are inherited can depend on it.
	 * @param effective		if true, the tags the tags belong to are added
	 */
	public Set<String> getTags(Object construct, @Nullable Class<?> targetClass, boolean effective) {
		if (construct instanceof UnknownTarget) {
			return effective ? getEffectiveTags(Collections.singleton(UnknownTarget.TAG)) : Collections.singleton(UnknownTarget.TAG);
		}
		if (isEmpty()) {
			return Collections.emptySet();
		}
		Set<String> tags = new LinkedHashSet<>(tagsByConstruct.getOrDefault(construct, Collections.emptySet()));
		for (Object ancestor : inheritance.apply(construct, targetClass)) {
			tags.addAll(tagsByConstruct.getOrDefault(ancestor, Collections.emptySet()));
		}
		rulesByTag.forEach((tag, rule) -> {
			if (rule.apply(construct) != null) {
				tags.add(tag);
			}
		});
		return effective ? getEffectiveTags(tags) : unmodifiableCopy(tags);
	}

	/**
	 * Returns where the tags of a construct come from: each direct tag with the construct it has been assigned to. If a tag has been assigned to
	 * several of these constructs, then the list contains it several times. The parameters are those of {@link #getTags(Object, Class, boolean)}.
	 */
	public List<TagAssignment> getTagAssignments(Object construct, @Nullable Class<?> targetClass) {
		if (construct instanceof UnknownTarget) {
			return Collections.singletonList(createTagAssignment(UnknownTarget.TAG, construct));
		}
		if (isEmpty()) {
			return Collections.emptyList();
		}
		Set<Object> taggedConstructs = new LinkedHashSet<>();
		taggedConstructs.add(construct);
		taggedConstructs.addAll(inheritance.apply(construct, targetClass));
		List<TagAssignment> assignments = new ArrayList<>();
		for (Object taggedConstruct : taggedConstructs) {
			for (String tag : tagsByConstruct.getOrDefault(taggedConstruct, Collections.emptySet())) {
				assignments.add(createTagAssignment(tag, taggedConstruct));
			}
		}
		rulesByTag.forEach((tag, rule) -> {
			Object taggedConstruct = rule.apply(construct);
			if (taggedConstruct != null) {
				assignments.add(createTagAssignment(tag, taggedConstruct));
			}
		});
		return Collections.unmodifiableList(assignments);
	}

	private TagAssignment createTagAssignment(String tag, Object construct) {
		return new TagAssignment(tag, construct, getDescription(tag), getEffectiveTags(getParentTags(tag)));
	}

	/**
	 * The tags {@code tag} directly belongs to
	 */
	Set<String> getParentTags(String tag) {
		return parentTagsByTag.getOrDefault(tag, Collections.emptySet());
	}

	/**
	 * Returns the description of a tag, or an empty string if there is none
	 */
	public String getDescription(String tag) {
		return descriptions.getOrDefault(tag, "");
	}

	/**
	 * Returns {@code tags} plus all tags they belong to, directly or indirectly
	 */
	public Set<String> getEffectiveTags(Set<String> tags) {
		Set<String> effectiveTags = new LinkedHashSet<>();
		Deque<String> tagsToProcess = new ArrayDeque<>(tags);
		while (!tagsToProcess.isEmpty()) {
			String tag = tagsToProcess.removeFirst();
			if (effectiveTags.add(tag)) {
				tagsToProcess.addAll(parentTagsByTag.getOrDefault(tag, Collections.emptySet()));
			}
		}
		return unmodifiableCopy(effectiveTags);
	}

	public static final class Builder
	{
		private final Map<Object, Set<String>>							tagsByConstruct		= new LinkedHashMap<>();
		private final Map<String, Function<Object, ?>>					rulesByTag			= new LinkedHashMap<>();
		private final Map<String, Set<String>>							parentTagsByTag		= new LinkedHashMap<>();
		private final Map<String, String>								descriptions		= new HashMap<>();
		private BiFunction<Object, Class<?>, ? extends Collection<?>>	inheritance			= (construct, targetClass) -> Collections.emptyList();

		private Builder() {}

		public Builder tag(Object construct, String... tags) {
			tagsByConstruct.computeIfAbsent(construct, c -> new LinkedHashSet<>()).addAll(Arrays.asList(tags));
			return this;
		}

		/**
		 * Assigns a tag with a rule. This suits tags for everything that has <i>not</i> been declared, because these constructs cannot be listed.
		 *
		 * @param rule	gets a construct and returns what the tag is assigned to (see {@link TagAssignment#getConstruct()}), e.g. the construct itself or a
		 *				group it belongs to, or {@code null} if the construct does not get the tag. Inherited constructs are not passed to the rule.
		 * @throws IllegalArgumentException if there is already a rule for this tag
		 */
		public Builder rule(String tag, Function<Object, ?> rule) {
			if (rulesByTag.putIfAbsent(tag, Objects.requireNonNull(rule)) != null) {
				throw new IllegalArgumentException("There is already a rule for the tag '" + tag + "'");
			}
			return this;
		}

		/**
		 * Declares that {@code tag} belongs to {@code parentTag}. Call this method several times if it belongs to several
		 * tags.
		 */
		public Builder relation(String tag, String parentTag) {
			parentTagsByTag.computeIfAbsent(tag, t -> new LinkedHashSet<>()).add(parentTag);
			return this;
		}

		/**
		 * Describes a tag for developers and log files, e.g. "Changes channels". Several modules can describe the same tag; different
		 * descriptions are joined.
		 */
		public Builder description(String tag, String description) {
			descriptions.merge(tag, description, (d1, d2) -> Arrays.asList(d1.split("; ")).contains(d2) ? d1 : d1 + "; " + d2);
			return this;
		}

		/**
		 * Sets the rule of the language which constructs a construct inherits tags from, e.g. in Java the methods a
		 * method overrides. By default, constructs inherit nothing.
		 *
		 * @param inheritance	gets the construct and the class of the object it is accessed on. The class is {@code null} if there is
		 *						no object or if its class is not known.
		 */
		public Builder inheritance(BiFunction<Object, Class<?>, ? extends Collection<?>> inheritance) {
			this.inheritance = inheritance;
			return this;
		}

		/**
		 * @throws IllegalArgumentException if a tag belongs to itself, directly or through other tags
		 */
		public Tags build() {
			return new Tags(tagsByConstruct, rulesByTag, parentTagsByTag, descriptions, inheritance);
		}
	}
}
