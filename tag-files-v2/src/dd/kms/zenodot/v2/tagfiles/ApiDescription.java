package dd.kms.zenodot.v2.tagfiles;

import dd.kms.zenodot.v2.core.access.TagFile;
import dd.kms.zenodot.v2.core.access.Tags;
import dd.kms.zenodot.v2.java.api.tags.ClassMembers;
import dd.kms.zenodot.v2.java.common.ReflectionUtils;

import java.lang.reflect.*;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Describes what an {@link AllowList} allows, e.g. for the prompt of an agent that writes scripts. Example:
 * <pre>
 * Tags:
 *   read: Reads measurement data
 *
 * class com.example.Channel
 *   final int index  // read
 *   String getName()  // read
 *   java.util.List&lt;com.example.Channel&gt; getChildren()  // read
 * </pre>
 * The order does not depend on the order of the files. Class names are qualified, except for those of {@code java.lang}. Parameters only have names if the
 * class has been compiled with {@code -parameters}.<br>
 * <br>
 * The description only contains what the files allow, not what {@code ParserSettingsBuilder.tag()} allows in addition. It omits
 * <ul>
 *     <li>members that are not public,</li>
 *     <li>the methods of {@code Object} if an entry allows all members of a class, unless the class overrides them, and</li>
 *     <li>entries for classes without members, which are only relevant for syntax such as {@code synchronized}.</li>
 * </ul>
 */
public final class ApiDescription
{
	private static final Comparator<Member>	MEMBER_COMPARATOR	= Comparator
		.<Member, Integer>comparing(member -> member instanceof Constructor ? 0 : member instanceof Field ? 1 : 2)
		.thenComparing(Member::getName);

	public static String create(AllowList allowList, JavaTagFile... files) {
		return create(allowList, Arrays.asList(files));
	}

	/**
	 * @return	the description, or an empty string if nothing is allowed
	 */
	public static String create(AllowList allowList, List<JavaTagFile> files) {
		return new ApiDescription(allowList.getTag(), files).describe();
	}

	private final String									allowedTag;
	private final Tags										tags;
	private final Map<String, String>						tagDescriptions		= new TreeMap<>();
	private final Map<Class<?>, Map<ClassMembers, Set<String>>>	tagsByClass		= new TreeMap<>(Comparator.comparing(Class::getName));

	private ApiDescription(String allowedTag, List<JavaTagFile> files) {
		this.allowedTag = allowedTag;
		Tags.Builder tagsBuilder = Tags.builder();
		for (JavaTagFile file : files) {
			TagFile tagFile = file.getFile();
			tagFile.addRelationsTo(tagsBuilder);
			tagFile.getTagInfos().forEach((tag, info) -> {
				if (!info.getDescription().isEmpty()) {
					tagDescriptions.merge(tag, info.getDescription(), (d1, d2) -> d1.equals(d2) ? d1 : d1 + "; " + d2);
				}
			});
			file.getTagsByConstruct().forEach((construct, constructTags) -> {
				if (construct instanceof ClassMembers) {
					ClassMembers members = (ClassMembers) construct;
					tagsByClass.computeIfAbsent(members.getClazz(), c -> new LinkedHashMap<>())
						.computeIfAbsent(members, m -> new TreeSet<>())
						.addAll(constructTags);
				}
			});
		}
		this.tags = tagsBuilder.build();
	}

	private String describe() {
		Set<String> usedTags = new TreeSet<>();
		List<String> classDescriptions = new ArrayList<>();
		tagsByClass.forEach((clazz, tagsByMembers) -> {
			List<String> lines = describeMembers(clazz, tagsByMembers, usedTags);
			if (!lines.isEmpty()) {
				classDescriptions.add(new TypeNames(clazz).describeClass() + "\n" + String.join("\n", lines) + "\n");
			}
		});
		List<String> tagLines = usedTags.stream()
			.filter(tagDescriptions::containsKey)
			.map(tag -> "  " + tag + ": " + tagDescriptions.get(tag) + "\n")
			.collect(Collectors.toList());
		if (!tagLines.isEmpty()) {
			classDescriptions.add(0, "Tags:\n" + String.join("", tagLines));
		}
		return String.join("\n", classDescriptions);
	}

	private List<String> describeMembers(Class<?> clazz, Map<ClassMembers, Set<String>> tagsByMembers, Set<String> usedTags) {
		TypeNames typeNames = new TypeNames(clazz);
		List<Member> members = getPublicMembers(clazz);
		Map<Member, String> signatures = new HashMap<>();
		members.forEach(member -> signatures.put(member, typeNames.describeMember(member)));
		members.sort(MEMBER_COMPARATOR.thenComparing(signatures::get));
		List<String> lines = new ArrayList<>();
		for (Member member : members) {
			Set<String> memberTags = new TreeSet<>();
			tagsByMembers.forEach((classMembers, assignedTags) -> {
				if (contains(classMembers, member)) {
					memberTags.addAll(assignedTags);
				}
			});
			if (tags.getEffectiveTags(memberTags).contains(allowedTag)) {
				memberTags.remove(allowedTag);
				usedTags.addAll(memberTags);
				lines.add("  " + signatures.get(member) + (memberTags.isEmpty() ? "" : "  // " + String.join(", ", memberTags)));
			}
		}
		return lines;
	}

	private static boolean contains(ClassMembers classMembers, Member member) {
		Class<?> clazz = classMembers.getClazz();
		if (classMembers.equals(ClassMembers.all(clazz))) {
			return clazz == Object.class || member.getDeclaringClass() != Object.class;
		}
		// an entry can name the overridden method, e.g. compareTo(Object) instead of compareTo(Channel)
		return classMembers.contains(member)
			|| classMembers.getMember() instanceof Method && member instanceof Method && ReflectionUtils.getBaseMethods((Method) member, clazz).contains(classMembers.getMember());
	}

	/**
	 * Returns the public members that {@link ClassMembers#all} contains and a script can use, without overridden methods
	 */
	private static List<Member> getPublicMembers(Class<?> clazz) {
		List<Member> members = new ArrayList<>();
		if (!Modifier.isAbstract(clazz.getModifiers())) {
			members.addAll(Arrays.asList(clazz.getConstructors()));
		}
		for (Field field : clazz.getFields()) {
			if (isMemberOf(clazz, field)) {
				members.add(field);
			}
		}
		Set<Method> overriddenMethods = new HashSet<>();
		List<Method> methods = new ArrayList<>(Arrays.asList(clazz.getMethods()));
		if (clazz.isInterface()) {
			methods.addAll(Arrays.asList(Object.class.getMethods()));
		}
		methods.removeIf(method -> method.isSynthetic() || !isMemberOf(clazz, method));
		methods.forEach(method -> overriddenMethods.addAll(ReflectionUtils.getBaseMethods(method, clazz)));
		methods.stream().filter(method -> !overriddenMethods.contains(method)).forEach(members::add);
		return members;
	}

	private static boolean isMemberOf(Class<?> clazz, Member member) {
		return !Modifier.isStatic(member.getModifiers()) || member.getDeclaringClass() == clazz;
	}

	/**
	 * The names of types as seen from a class: in {@code class ChannelList extends ArrayList<Channel>}, the method {@code E get(int)} returns a
	 * {@code Channel}
	 */
	private static final class TypeNames
	{
		private final Class<?>						clazz;
		private final Map<TypeVariable<?>, String>	typeArguments	= new HashMap<>();

		TypeNames(Class<?> clazz) {
			this.clazz = clazz;
			addTypeArguments(clazz);
		}

		private void addTypeArguments(Class<?> clazz) {
			List<Type> superTypes = new ArrayList<>(Arrays.asList(clazz.getGenericInterfaces()));
			if (clazz.getGenericSuperclass() != null) {
				superTypes.add(clazz.getGenericSuperclass());
			}
			for (Type superType : superTypes) {
				Class<?> superClass = (Class<?>) (superType instanceof ParameterizedType ? ((ParameterizedType) superType).getRawType() : superType);
				TypeVariable<?>[] typeParameters = superClass.getTypeParameters();
				for (int i = 0; i < typeParameters.length; i++) {
					// without type arguments, the members are erased
					Type typeArgument = superType instanceof ParameterizedType ? ((ParameterizedType) superType).getActualTypeArguments()[i] : typeParameters[i].getBounds()[0];
					typeArguments.putIfAbsent(typeParameters[i], getName(typeArgument));
				}
				addTypeArguments(superClass);
			}
		}

		String describeClass() {
			String kind = clazz.isInterface() ? "interface" : clazz.isEnum() ? "enum" : "class";
			return kind + " " + getClassName(clazz) + describeTypeParameters(clazz.getTypeParameters());
		}

		String describeMember(Member member) {
			String modifiers = Modifier.isStatic(member.getModifiers()) ? "static " : "";
			if (member instanceof Field) {
				return modifiers + (Modifier.isFinal(member.getModifiers()) ? "final " : "") + getName(((Field) member).getGenericType()) + " " + member.getName();
			}
			Executable executable = (Executable) member;
			String typeParameters = describeTypeParameters(executable.getTypeParameters());
			String result = member instanceof Method ? getName(((Method) member).getGenericReturnType()) + " " + member.getName() : clazz.getSimpleName();
			return modifiers + (typeParameters.isEmpty() ? "" : typeParameters + " ") + result + "(" + describeParameters(executable) + ")";
		}

		private String describeParameters(Executable executable) {
			Type[] types = executable.getGenericParameterTypes();
			Parameter[] parameters = executable.getParameters();
			List<String> descriptions = new ArrayList<>();
			for (int i = 0; i < types.length; i++) {
				String type = getName(types[i]);
				if (executable.isVarArgs() && i == types.length - 1) {
					type = type.substring(0, type.length() - "[]".length()) + "...";
				}
				boolean hasName = parameters.length == types.length && parameters[i].isNamePresent();
				descriptions.add(hasName ? type + " " + parameters[i].getName() : type);
			}
			return String.join(", ", descriptions);
		}

		private String describeTypeParameters(TypeVariable<?>[] typeParameters) {
			return typeParameters.length == 0 ? "" : Arrays.stream(typeParameters)
				.map(typeParameter -> typeParameter.getName() + describeBounds(" extends ", typeParameter.getBounds()))
				.collect(Collectors.joining(", ", "<", ">"));
		}

		private String describeBounds(String keyword, Type[] bounds) {
			return bounds.length == 0 || bounds[0] == Object.class ? "" : keyword + Arrays.stream(bounds).map(this::getName).collect(Collectors.joining(" & "));
		}

		private String getName(Type type) {
			if (type instanceof Class) {
				Class<?> c = (Class<?>) type;
				return c.isArray() ? getName(c.getComponentType()) + "[]" : getClassName(c);
			}
			if (type instanceof GenericArrayType) {
				return getName(((GenericArrayType) type).getGenericComponentType()) + "[]";
			}
			if (type instanceof ParameterizedType) {
				ParameterizedType parameterizedType = (ParameterizedType) type;
				return getName(parameterizedType.getRawType()) + Arrays.stream(parameterizedType.getActualTypeArguments()).map(this::getName).collect(Collectors.joining(", ", "<", ">"));
			}
			if (type instanceof WildcardType) {
				WildcardType wildcardType = (WildcardType) type;
				return "?" + (wildcardType.getLowerBounds().length > 0 ? describeBounds(" super ", wildcardType.getLowerBounds()) : describeBounds(" extends ", wildcardType.getUpperBounds()));
			}
			return typeArguments.getOrDefault(type, type.getTypeName());
		}

		private static String getClassName(Class<?> clazz) {
			String name = clazz.getCanonicalName() != null ? clazz.getCanonicalName() : clazz.getName();
			return clazz.getPackage() == Object.class.getPackage() ? name.substring("java.lang.".length()) : name;
		}
	}
}
