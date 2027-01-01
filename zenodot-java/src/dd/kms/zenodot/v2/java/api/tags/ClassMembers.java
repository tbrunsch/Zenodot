package dd.kms.zenodot.v2.java.api.tags;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Member;
import java.lang.reflect.Modifier;
import java.util.Objects;

/**
 * Stands for one, several or all members of a class when assigning tags, e.g.
 * {@code settingsBuilder.tag(ClassMembers.all(Channel.class), "measurement")}. It is no construct a script accesses, so it never
 * appears in a {@link dd.kms.zenodot.v2.core.access.ConstructUse} or {@link dd.kms.zenodot.v2.core.access.Access}.<br>
 * <br>
 * <b>Which accesses are meant?</b> The object whose member is accessed must be an instance of the class, and the class itself must
 * have the member, declared or inherited. Examples:
 * <ul>
 *     <li>{@code all(List.class)} contains {@code size()} of an {@code ArrayList}, but not {@code trimToSize()}, because a
 *     {@code List} does not have this method.</li>
 *     <li>{@code member(Channel.class, toStringMethod)} means {@code toString()} of channels only, no matter whether
 *     {@code Channel} overrides it.</li>
 * </ul>
 * Static members and constructors are not accessed on an object. They only belong to the class that declares them.<br>
 * <br>
 * The members are not listed when the tag is assigned. So {@code all(Channel.class)} also contains a method that is added to
 * {@code Channel} or one of its super types in the next version, and all methods a class inherits, e.g. {@code getClass()}.
 */
public final class ClassMembers
{
	private final Class<?>	clazz;

	/**
	 * The name of the methods, or {@link #CONSTRUCTORS}, or the {@link Member}, or {@code null} for all members
	 */
	@Nullable
	private final Object	selection;

	private static final Object	CONSTRUCTORS	= new Object()
	{
		@Override
		public String toString() {
			return "new(*)";
		}
	};

	private ClassMembers(Class<?> clazz, @Nullable Object selection) {
		this.clazz = Objects.requireNonNull(clazz);
		this.selection = selection;
	}

	/**
	 * All fields, methods and constructors of a class
	 */
	public static ClassMembers all(Class<?> clazz) {
		return new ClassMembers(clazz, null);
	}

	/**
	 * All methods of a class with a certain name
	 */
	public static ClassMembers methods(Class<?> clazz, String name) {
		return new ClassMembers(clazz, Objects.requireNonNull(name));
	}

	/**
	 * All constructors of a class
	 */
	public static ClassMembers constructors(Class<?> clazz) {
		return new ClassMembers(clazz, CONSTRUCTORS);
	}

	/**
	 * A single member of a class
	 *
	 * @param member	a member that {@code clazz} declares or inherits
	 * @throws IllegalArgumentException if {@code clazz} does not have the member
	 */
	public static ClassMembers member(Class<?> clazz, Member member) {
		Class<?> declaringClass = member.getDeclaringClass();
		boolean onlyInDeclaringClass = member instanceof Constructor || Modifier.isStatic(member.getModifiers());
		if (onlyInDeclaringClass ? declaringClass != clazz : !declaringClass.isAssignableFrom(clazz)) {
			throw new IllegalArgumentException(clazz + " does not have the member " + member);
		}
		return new ClassMembers(clazz, member);
	}

	public Class<?> getClazz() {
		return clazz;
	}

	/**
	 * The member, or {@code null} if this object does not stand for a single member
	 */
	@Nullable
	public Member getMember() {
		return selection instanceof Member ? (Member) selection : null;
	}

	/**
	 * Returns true if {@code member}, which {@link #getClazz() the class} declares or inherits, belongs to the members this object stands for
	 */
	public boolean contains(Member member) {
		return selection == null
			|| selection.equals(member)
			|| (member instanceof Constructor ? selection == CONSTRUCTORS : member instanceof Executable && selection.equals(member.getName()));
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof ClassMembers && clazz == ((ClassMembers) o).clazz && Objects.equals(selection, ((ClassMembers) o).selection);
	}

	@Override
	public int hashCode() {
		return Objects.hash(clazz, selection);
	}

	@Override
	public String toString() {
		return clazz.getName() + "#" + (selection == null ? "*" : selection instanceof String ? selection + "(*)" : selection);
	}
}
