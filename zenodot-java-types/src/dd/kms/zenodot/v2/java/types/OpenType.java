package dd.kms.zenodot.v2.java.types;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.lang.reflect.TypeVariable;
import java.util.ArrayList;
import java.util.List;

/**
 * An open type variable: the type argument that {@link TypeInference} determines for one call, with the conditions found
 * so far. Each instance only equals itself.
 */
final class OpenType implements JavaType
{
	/**
	 * {@code null} for the type of an expression with several possible results, see {@link TypeInference#join}
	 */
	@Nullable
	final TypeVariable<?>	declaration;

	/**
	 * Types that the type argument must be equal to
	 */
	final List<JavaType>	exactTypes	= new ArrayList<>();

	/**
	 * Types that must fit the type argument, e.g. those of arguments
	 */
	final List<JavaType>	lowerBounds	= new ArrayList<>();

	/**
	 * Types that the type argument must fit, e.g. the expected type
	 */
	final List<JavaType>	upperBounds	= new ArrayList<>();

	/**
	 * The bound that the method declares, e.g. {@code Collection<T>} for {@code C extends Collection<T>}
	 */
	@Nullable
	JavaType				declaredBound;

	/**
	 * Set when the type argument must not change anymore, e.g. because it is the type of a lambda parameter
	 */
	@Nullable
	JavaType				solution;

	/**
	 * Type arguments can depend on each other
	 */
	boolean					isBeingSolved;

	/**
	 * How many type variables are being solved including this one, see {@link TypeInference}
	 */
	int						solvingDepth;

	OpenType(@Nullable TypeVariable<?> declaration) {
		this.declaration = declaration;
	}

	@Override
	@Nullable
	public Class<?> toClass() {
		return TypeInference.getType(this).toClass();
	}

	@Override
	public String getName() {
		return TypeInference.getType(this).getName();
	}

	@Override
	public boolean isPrimitive() {
		return false;
	}

	@Override
	public boolean isNullType() {
		return false;
	}

	@Override
	public String toString() {
		return getName();
	}
}
