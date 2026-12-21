package dd.kms.zenodot.v2.java.api.eval;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.api.completion.CallerContext;
import dd.kms.zenodot.v2.java.api.matching.TypeMatch;
import dd.kms.zenodot.v2.java.impl.matching.MatchRatings;

import java.util.Arrays;
import java.util.List;

/**
 * What the evaluation of a node is expected to yield. It is used to rate completions, to type lambdas, and
 * to provide string literal completions for arguments of executables.
 */
public final class Expectation
{
	public static final Expectation	NONE	= new Expectation(null, null, null);

	public static Expectation of(Class<?>... expectedTypes) {
		return new Expectation(ImmutableList.copyOf(expectedTypes), null, null);
	}

	@Nullable
	private final List<Class<?>>	expectedTypes;
	@Nullable
	private final CallerContext		callerContext;
	@Nullable
	private final Class<?>[]		lambdaParameterTypes;

	public Expectation(@Nullable List<Class<?>> expectedTypes, @Nullable CallerContext callerContext, @Nullable Class<?>[] lambdaParameterTypes) {
		this.expectedTypes = expectedTypes == null ? null : ImmutableList.copyOf(expectedTypes);
		this.callerContext = callerContext;
		this.lambdaParameterTypes = lambdaParameterTypes == null ? null : Arrays.copyOf(lambdaParameterTypes, lambdaParameterTypes.length);
	}

	/**
	 * Returns the expected types or {@code null} if there are no expectations
	 */
	@Nullable
	public List<Class<?>> getExpectedTypes() {
		return expectedTypes;
	}

	@Nullable
	public CallerContext getCallerContext() {
		return callerContext;
	}

	/**
	 * Parameter types for a lambda that override those of the functional interface
	 */
	@Nullable
	public Class<?>[] getLambdaParameterTypes() {
		return lambdaParameterTypes == null ? null : Arrays.copyOf(lambdaParameterTypes, lambdaParameterTypes.length);
	}

	public Expectation withLambdaParameterTypes(@Nullable Class<?>[] lambdaParameterTypes) {
		return new Expectation(expectedTypes, callerContext, lambdaParameterTypes);
	}

	/**
	 * Rates how well a value of type {@code type} meets the expectation. Without expectations, every type
	 * is a full match.
	 */
	public TypeMatch rateTypeMatch(@Nullable Class<?> type) {
		if (expectedTypes == null) {
			return TypeMatch.FULL;
		}
		return expectedTypes.stream()
			.map(expectedType -> MatchRatings.rateTypeMatch(expectedType, type))
			.min(TypeMatch::compareTo)
			.orElse(TypeMatch.NONE);
	}
}
