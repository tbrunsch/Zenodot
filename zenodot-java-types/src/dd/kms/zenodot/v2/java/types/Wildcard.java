package dd.kms.zenodot.v2.java.types;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.util.Objects;

/**
 * A type argument {@code ?}, {@code ? extends T} or {@code ? super T}. A wildcard with a lower bound can have an upper
 * bound as well: the bound that the class declares for its type parameter.
 */
final class Wildcard implements JavaType
{
	@Nullable
	private final JavaType	upperBound;
	@Nullable
	private final JavaType	lowerBound;

	Wildcard(@Nullable JavaType upperBound, @Nullable JavaType lowerBound) {
		this.upperBound = upperBound;
		this.lowerBound = lowerBound;
	}

	/**
	 * What a value of this type can be read as
	 */
	JavaType getUpperBound() {
		return upperBound == null ? JavaTypes.OBJECT : GenericTypes.toValueType(upperBound);
	}

	@Nullable
	JavaType getLowerBound() {
		return lowerBound;
	}

	@Override
	@Nullable
	public Class<?> toClass() {
		return getUpperBound().toClass();
	}

	@Override
	public String getName() {
		if (lowerBound != null) {
			return "? super " + getBoundName(lowerBound);
		}
		return upperBound == null ? "?" : "? extends " + getBoundName(upperBound);
	}

	/**
	 * The bound can be a wildcard itself if it was a type variable, e.g. {@code Comparator<? super E>} of a
	 * {@code List<? extends Number>}
	 */
	private static String getBoundName(JavaType bound) {
		return GenericTypes.toValueType(bound).getName();
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) return true;
		if (o == null || getClass() != o.getClass()) return false;
		Wildcard that = (Wildcard) o;
		return Objects.equals(upperBound, that.upperBound) && Objects.equals(lowerBound, that.lowerBound);
	}

	@Override
	public int hashCode() {
		return Objects.hash(upperBound, lowerBound);
	}

	@Override
	public String toString() {
		return getName();
	}
}
