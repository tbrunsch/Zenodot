package dd.kms.zenodot.v2.core.access;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Something that is read, written or called because of another access, see {@link AccessTargetProvider}
 */
public final class AccessTarget
{
	/**
	 * For a call without an object. {@code arguments} are only needed if listeners or other providers use them.
	 */
	public static AccessTarget call(Object construct, Object... arguments) {
		return callOn(null, construct, arguments);
	}

	/**
	 * For a method that is called on {@code instance}
	 */
	public static AccessTarget callOn(@Nullable Object instance, Object construct, Object... arguments) {
		return new AccessTarget(construct, AccessKind.CALL, instance, arguments);
	}

	/**
	 * @param instance	the object whose field is read, or {@code null} if there is none
	 */
	public static AccessTarget read(@Nullable Object instance, Object construct) {
		return new AccessTarget(construct, AccessKind.READ, instance);
	}

	/**
	 * @param instance	the object whose field is written, or {@code null} if there is none
	 */
	public static AccessTarget write(@Nullable Object instance, Object construct, @Nullable Object value) {
		return new AccessTarget(construct, AccessKind.WRITE, instance, value);
	}

	static AccessTarget unknown(String reason) {
		return new AccessTarget(new UnknownTarget(reason), AccessKind.CALL, null);
	}

	private final Object		construct;
	private final AccessKind	kind;
	@Nullable
	private final Object		instance;
	private final List<Object>	arguments;

	private AccessTarget(Object construct, AccessKind kind, @Nullable Object instance, Object... arguments) {
		this.construct = Objects.requireNonNull(construct, "The construct of a target must not be null");
		this.kind = kind;
		this.instance = instance;
		this.arguments = Collections.unmodifiableList(Arrays.asList(arguments.clone()));
	}

	Object getConstruct() {
		return construct;
	}

	AccessKind getKind() {
		return kind;
	}

	@Nullable
	Object getInstance() {
		return instance;
	}

	List<Object> getArguments() {
		return arguments;
	}
}
