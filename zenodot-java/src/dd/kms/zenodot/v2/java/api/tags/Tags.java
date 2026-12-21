package dd.kms.zenodot.v2.java.api.tags;

import com.google.common.collect.ImmutableSet;
import com.google.common.collect.SetMultimap;
import com.google.common.collect.LinkedHashMultimap;
import dd.kms.zenodot.v2.java.common.ReflectionUtils;

import java.lang.reflect.Method;
import java.util.*;

/**
 * Tags assigned to constructs and relations between tags.<br>
 * <br>
 * <b>Constructs</b> are packages ({@link PackageRef}), classes, fields, methods, constructors, and node classes
 * of extensions.<br>
 * <b>Inheritance:</b> A tag on a method also applies to all methods overriding it, a tag on a class also to
 * its subclasses. A tag on a class does not apply to its members.<br>
 * <b>Relations:</b> A tag can belong to other tags (e.g. "file modification" belongs to "file"). The
 * effective tags of a construct are its tags plus all tags they belong to, directly or indirectly. Cycles
 * are allowed.
 */
public final class Tags
{
	public static final Tags	NONE	= new Tags(LinkedHashMultimap.create(), LinkedHashMultimap.create());

	private final SetMultimap<Object, String>	tagsByConstruct;
	private final SetMultimap<String, String>	parentTagsByTag;

	public Tags(SetMultimap<Object, String> tagsByConstruct, SetMultimap<String, String> parentTagsByTag) {
		this.tagsByConstruct = LinkedHashMultimap.create(tagsByConstruct);
		this.parentTagsByTag = LinkedHashMultimap.create(parentTagsByTag);
	}

	public boolean isEmpty() {
		return tagsByConstruct.isEmpty();
	}

	/**
	 * Returns the tags of a construct including inherited ones (see class comment)
	 *
	 * @param effective	if true, the tags the tags belong to are added
	 */
	public Set<String> getTags(Object construct, boolean effective) {
		Set<String> tags = new LinkedHashSet<>(tagsByConstruct.get(construct));
		if (construct instanceof Method) {
			for (Method baseMethod : ReflectionUtils.getBaseMethods((Method) construct)) {
				tags.addAll(tagsByConstruct.get(baseMethod));
			}
		} else if (construct instanceof Class) {
			for (Class<?> superType : getSuperTypes((Class<?>) construct)) {
				tags.addAll(tagsByConstruct.get(superType));
			}
		}
		return effective ? getEffectiveTags(tags) : ImmutableSet.copyOf(tags);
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
				tagsToProcess.addAll(parentTagsByTag.get(tag));
			}
		}
		return ImmutableSet.copyOf(effectiveTags);
	}

	private static Set<Class<?>> getSuperTypes(Class<?> clazz) {
		Set<Class<?>> superTypes = new LinkedHashSet<>();
		Deque<Class<?>> classesToProcess = new ArrayDeque<>();
		classesToProcess.add(clazz);
		while (!classesToProcess.isEmpty()) {
			Class<?> currentClass = classesToProcess.removeFirst();
			Class<?> superClass = currentClass.getSuperclass();
			if (superClass != null && superTypes.add(superClass)) {
				classesToProcess.add(superClass);
			}
			for (Class<?> superInterface : currentClass.getInterfaces()) {
				if (superTypes.add(superInterface)) {
					classesToProcess.add(superInterface);
				}
			}
		}
		return superTypes;
	}
}
