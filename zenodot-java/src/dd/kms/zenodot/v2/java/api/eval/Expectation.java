package dd.kms.zenodot.v2.java.api.eval;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.api.completion.CallerContext;
import dd.kms.zenodot.v2.java.api.matching.TypeMatch;
import dd.kms.zenodot.v2.java.impl.matching.MatchRatings;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;

import java.util.Arrays;
import java.util.List;

/**
 * What the evaluation of a node is expected to yield. It is used to rate completions, to type lambdas and switch
 * expressions, and to provide string literal completions for arguments of executables.<br>
 * <br>
 * Its {@link Kind} says whether the expected types are a target type in the sense of Java (JLS, chapter 5) or only a
 * hint. Java gives poly expressions the type of their target, but not in every context:
 * <ul>
 *     <li>{@code Object o = switch (1) { case 1 -> 1; default -> 2L; };} yields the {@code Integer 1}: in an
 *     assignment, the switch expression converts each result to the target type {@code Object}.</li>
 *     <li>{@code (Object) switch (1) { case 1 -> 1; default -> 2L; }} yields the {@code Long 1}: a cast is no target
 *     for a switch expression, which therefore gets the type {@code long} of its results. A lambda, however, takes
 *     the type of a cast.</li>
 *     <li>{@code Object o = -switch (1) { case 1 -> 1; default -> 2L; };} yields the {@code Long -1}: the operand of
 *     {@code -} has no target type. The expected type {@code Object} is passed on only as hint for rating
 *     completions.</li>
 * </ul>
 */
public final class Expectation
{
	public static final Expectation	NONE	= new Expectation(null, null, null, Kind.HINT);

	/**
	 * Returns an expectation for an assignment or an invocation context, e.g. for the initializer of a variable or
	 * for an argument
	 */
	public static Expectation of(JavaType... expectedTypes) {
		return new Expectation(ImmutableList.copyOf(expectedTypes), null, null, Kind.ASSIGNMENT_OR_INVOCATION);
	}

	/**
	 * Returns an expectation for the operand of a cast to {@code targetType}
	 */
	public static Expectation castTo(JavaType targetType) {
		return new Expectation(ImmutableList.of(targetType), null, null, Kind.CAST);
	}

	/**
	 * Returns an expectation that only rates completions, e.g. {@code int} for an array index
	 */
	public static Expectation hint(Class<?>... expectedTypes) {
		JavaType[] types = new JavaType[expectedTypes.length];
		for (int i = 0; i < types.length; i++) {
			types[i] = JavaTypes.of(expectedTypes[i]);
		}
		return new Expectation(ImmutableList.copyOf(types), null, null, Kind.HINT);
	}

	@Nullable
	private final List<JavaType>	expectedTypes;
	@Nullable
	private final CallerContext		callerContext;
	@Nullable
	private final Class<?>[]		lambdaParameterTypes;
	private final Kind				kind;

	/**
	 * Creates an expectation for an assignment or an invocation context
	 */
	public Expectation(@Nullable List<JavaType> expectedTypes, @Nullable CallerContext callerContext, @Nullable Class<?>[] lambdaParameterTypes) {
		this(expectedTypes, callerContext, lambdaParameterTypes, Kind.ASSIGNMENT_OR_INVOCATION);
	}

	private Expectation(@Nullable List<JavaType> expectedTypes, @Nullable CallerContext callerContext, @Nullable Class<?>[] lambdaParameterTypes, Kind kind) {
		this.expectedTypes = expectedTypes == null ? null : ImmutableList.copyOf(expectedTypes);
		this.callerContext = callerContext;
		this.lambdaParameterTypes = lambdaParameterTypes == null ? null : Arrays.copyOf(lambdaParameterTypes, lambdaParameterTypes.length);
		this.kind = expectedTypes == null ? Kind.HINT : kind;
	}

	/**
	 * Returns the expected types or {@code null} if there are no expectations
	 */
	@Nullable
	public List<JavaType> getExpectedTypes() {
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
		return new Expectation(expectedTypes, callerContext, lambdaParameterTypes, kind);
	}

	public Kind getKind() {
		return kind;
	}

	/**
	 * Returns this expectation as hint, e.g. for the operand of a unary operator, which has no target type in Java,
	 * but whose completions are rated by the expected type of the operation
	 */
	public Expectation asHint() {
		return kind == Kind.HINT ? this : new Expectation(expectedTypes, callerContext, lambdaParameterTypes, Kind.HINT);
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
			.map(expectedType -> MatchRatings.rateTypeMatch(expectedType.toClass(), type))
			.min(TypeMatch::compareTo)
			.orElse(TypeMatch.NONE);
	}

	/**
	 * The kinds of contexts of the JLS, chapter 5, as far as they make a difference for Zenodot. Completions are
	 * rated by the expected types of every kind.
	 */
	public enum Kind
	{
		/**
		 * The expected types are no target type, e.g. for an array index, a condition or the operand of a unary
		 * operator. Lambdas and switch expressions ignore them.
		 */
		HINT,

		/**
		 * Assignment or invocation context: lambdas, method references and switch expressions get the expected type
		 */
		ASSIGNMENT_OR_INVOCATION,

		/**
		 * Casting context: lambdas and method references get the expected type, but switch expressions get the
		 * type of their results
		 */
		CAST
	}
}
