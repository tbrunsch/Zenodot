package dd.kms.zenodot.v2.java.impl.result.codecompletions;

import dd.kms.zenodot.v2.java.api.matching.MatchRating;
import dd.kms.zenodot.v2.java.api.result.CodeCompletionType;
import dd.kms.zenodot.v2.java.api.result.codecompletions.CodeCompletionMethod;
import dd.kms.zenodot.v2.java.impl.result.codecompletions.AbstractCodeCompletion;

import java.lang.reflect.Method;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

class CodeCompletionMethodImpl extends AbstractCodeCompletion implements CodeCompletionMethod
{
	private final Method	method;

	/**
	 * If true, then only the name is inserted (method reference)
	 */
	private final boolean	nameOnly;

	CodeCompletionMethodImpl(Method method, int insertionBegin, int insertionEnd, MatchRating rating) {
		this(method, insertionBegin, insertionEnd, rating, false);
	}

	CodeCompletionMethodImpl(Method method, int insertionBegin, int insertionEnd, MatchRating rating, boolean nameOnly) {
		super(CodeCompletionType.METHOD, insertionBegin, insertionEnd, rating);
		this.method = method;
		this.nameOnly = nameOnly;
	}

	@Override
	public Method getMethod() {
		return method;
	}

	@Override
	public int getCaretPositionAfterInsertion() {
		boolean hasArguments = method.getParameterCount() > 0 && !nameOnly;
		return getInsertionBegin() + (hasArguments
				? method.getName().length() + 1
				: getTextToInsert().length());
	}

	@Override
	public String getTextToInsert() {
		return nameOnly ? method.getName() : method.getName() + "()";
	}

	@Override
	public String toString() {
		final String argumentsAsString;
		Class<?>[] parameterTypes = method.getParameterTypes();
		int numParameters = parameterTypes.length;
		if (method.isVarArgs()) {
			int lastArgumentIndex = numParameters - 1;
			argumentsAsString = IntStream.range(0, numParameters)
				.mapToObj(i -> i == lastArgumentIndex ? parameterTypes[i].getComponentType().getSimpleName() + "..." : parameterTypes[i].getSimpleName())
				.collect(Collectors.joining(", "));
		} else {
			argumentsAsString = IntStream.range(0, numParameters)
				.mapToObj(i -> parameterTypes[i].getSimpleName())
				.collect(Collectors.joining(", "));
		}
		return method.getName()
			+ "("
			+ argumentsAsString
			+ ")";
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) return true;
		if (o == null || getClass() != o.getClass()) return false;
		if (!super.equals(o)) return false;
		CodeCompletionMethodImpl that = (CodeCompletionMethodImpl) o;
		return nameOnly == that.nameOnly && Objects.equals(method, that.method);
	}

	@Override
	public int hashCode() {
		return Objects.hash(super.hashCode(), method, nameOnly);
	}
}
