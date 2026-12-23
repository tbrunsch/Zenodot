package dd.kms.zenodot.v2.java.api.completion;

import com.google.common.collect.ImmutableSet;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.common.GeneralizedExecutable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Describes the call whose argument is currently evaluated: the candidate executables, the values of the
 * previous arguments and the caller. Values can be {@link Value#INDETERMINATE} if they are not known.
 */
public final class CallerContext
{
	private final Set<GeneralizedExecutable>	executables;
	private final List<Object>					previousParameters;
	@Nullable
	private final Object						caller;

	public CallerContext(Collection<? extends GeneralizedExecutable> executables, List<Object> previousParameters, @Nullable Object caller) {
		this.executables = ImmutableSet.copyOf(executables);
		this.previousParameters = new ArrayList<>(previousParameters);
		this.caller = caller;
	}

	/**
	 * Returns the executables of which an argument is evaluated: methods or constructors of a class, or methods
	 * declared in the script
	 */
	public Set<GeneralizedExecutable> getExecutables() {
		return executables;
	}

	/**
	 * Returns the index of the argument that is evaluated
	 */
	public int getParameterIndex() {
		return previousParameters.size();
	}

	/**
	 * Returns the values of the previous arguments. They may be {@link Value#INDETERMINATE}.
	 */
	public List<Object> getPreviousParameters() {
		return Collections.unmodifiableList(previousParameters);
	}

	/**
	 * Returns the value of the argument with index {@code paramIndex}, cast to {@code paramType}
	 *
	 * @throws IllegalStateException if the value is indeterminate or not of the expected type
	 * @throws IndexOutOfBoundsException if no argument with the given index exists
	 */
	@Nullable
	public <T> T getParameter(int paramIndex, Class<T> paramType, String paramDescription) {
		Object paramValue = previousParameters.get(paramIndex);
		if (paramValue == Value.INDETERMINATE) {
			throw new IllegalStateException(paramDescription + " is undetermined");
		}
		if (paramValue == null) {
			return null;
		}
		if (!paramType.isInstance(paramValue)) {
			throw new IllegalStateException(paramDescription + " is not of expected type " + paramType.getSimpleName());
		}
		return paramType.cast(paramValue);
	}

	/**
	 * Returns {@code null} for constructors, static methods and methods declared in the script, {@link Value#INDETERMINATE} if the
	 * instance is not known, and the instance otherwise
	 */
	@Nullable
	public Object getCaller() {
		return caller;
	}

	/**
	 * Returns the caller cast to {@code callerType}
	 *
	 * @throws IllegalStateException if the caller is indeterminate or not of the expected type
	 */
	public <T> T getCaller(Class<T> callerType, String callerDescription) {
		if (caller == Value.INDETERMINATE) {
			throw new IllegalStateException(callerDescription + " is undetermined");
		}
		if (!callerType.isInstance(caller)) {
			throw new IllegalStateException(callerDescription + " is not of expected type " + callerType.getSimpleName());
		}
		return callerType.cast(caller);
	}
}
