package dd.kms.zenodot.v2.java.api.eval;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;

/**
 * The result of evaluating a node: an object with its declared type, a type (e.g. {@code String} in
 * {@code String.valueOf(1)}), a package (e.g. {@code java.util} in {@code java.util.List}) or nothing
 * (statements, void methods).<br>
 * <br>
 * When an object is not known because it was not evaluated (e.g. during code completion without side
 * effects), then its value is {@link #INDETERMINATE} and only its declared type is known. An object value
 * that can be assigned to (a variable, a field, an array element) has a {@link Setter}.
 */
public final class Value
{
	public enum Kind { OBJECT, TYPE, PACKAGE, VOID }

	public static final Object	INDETERMINATE	= new Object() {
		@Override
		public String toString() {
			return "indeterminate";
		}
	};

	public static final Value	VOID			= new Value(Kind.VOID, null, JavaTypes.VOID, null, null);

	public static Value of(@Nullable Object object, JavaType declaredType) {
		return new Value(Kind.OBJECT, object, declaredType, null, null);
	}

	public static Value of(@Nullable Object object, JavaType declaredType, @Nullable Setter setter) {
		return new Value(Kind.OBJECT, object, declaredType, setter, null);
	}

	public static Value indeterminate(JavaType declaredType) {
		return new Value(Kind.OBJECT, INDETERMINATE, declaredType, null, null);
	}

	public static Value ofType(JavaType type) {
		return new Value(Kind.TYPE, null, type, null, null);
	}

	public static Value ofPackage(String packageName) {
		return new Value(Kind.PACKAGE, null, JavaTypes.VOID, null, packageName);
	}

	private final Kind		kind;
	@Nullable
	private final Object	object;
	private final JavaType	declaredType;
	@Nullable
	private final Setter	setter;
	@Nullable
	private final String	packageName;

	private Value(Kind kind, @Nullable Object object, JavaType declaredType, @Nullable Setter setter, @Nullable String packageName) {
		this.kind = kind;
		this.object = object;
		this.declaredType = declaredType;
		this.setter = setter;
		this.packageName = packageName;
	}

	public Kind getKind() {
		return kind;
	}

	public boolean isObject() {
		return kind == Kind.OBJECT;
	}

	public boolean isIndeterminate() {
		return object == INDETERMINATE;
	}

	/**
	 * Returns the object or {@code null} for non-objects
	 *
	 * @throws IllegalStateException if the object is not known. Check {@link #isIndeterminate()} first: an analysis computes
	 * only the types of many values.
	 */
	@Nullable
	public Object getObject() {
		if (isIndeterminate()) {
			throw new IllegalStateException("The value of type " + declaredType + " is not known. Check isIndeterminate() before calling getObject().");
		}
		return object;
	}

	/**
	 * Like {@link #getObject()}, but returns {@link #INDETERMINATE} if the object is not known. For code that only passes the
	 * object on, e.g. to a {@link Setter}, or that compares it with {@link #INDETERMINATE} itself.
	 */
	@Nullable
	public Object getObjectOrIndeterminate() {
		return object;
	}

	/**
	 * For objects the declared type, for types the type itself
	 */
	public JavaType getDeclaredType() {
		return declaredType;
	}

	@Nullable
	public Class<?> getDeclaredClass() {
		return declaredType.toClass();
	}

	@Nullable
	public Setter getSetter() {
		return setter;
	}

	@Nullable
	public String getPackageName() {
		return packageName;
	}

	public Value withoutSetter() {
		return setter == null ? this : new Value(kind, object, declaredType, null, packageName);
	}

	public Value withDeclaredType(JavaType type) {
		return new Value(kind, object, type, setter, packageName);
	}

	@Override
	public String toString() {
		switch (kind) {
			case TYPE:		return "type " + declaredType;
			case PACKAGE:	return "package " + packageName;
			case VOID:		return "void";
			default:		return object + " (" + declaredType + ")";
		}
	}

	/**
	 * Assigns a new object to a variable, field or array element
	 */
	@FunctionalInterface
	public interface Setter
	{
		void set(@Nullable Object object) throws Exception;
	}
}
