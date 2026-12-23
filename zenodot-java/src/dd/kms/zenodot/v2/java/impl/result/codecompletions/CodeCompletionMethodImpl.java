package dd.kms.zenodot.v2.java.impl.result.codecompletions;

import dd.kms.zenodot.v2.java.api.matching.MatchRating;
import dd.kms.zenodot.v2.java.api.result.CodeCompletionType;
import dd.kms.zenodot.v2.java.api.result.codecompletions.CodeCompletionMethod;
import dd.kms.zenodot.v2.java.common.GeneralizedExecutable;

import java.util.Objects;

class CodeCompletionMethodImpl extends AbstractCodeCompletion implements CodeCompletionMethod
{
	private final GeneralizedExecutable	method;

	/**
	 * If true, then only the name is inserted (method reference)
	 */
	private final boolean				nameOnly;

	CodeCompletionMethodImpl(GeneralizedExecutable method, int insertionBegin, int insertionEnd, MatchRating rating) {
		this(method, insertionBegin, insertionEnd, rating, false);
	}

	CodeCompletionMethodImpl(GeneralizedExecutable method, int insertionBegin, int insertionEnd, MatchRating rating, boolean nameOnly) {
		super(CodeCompletionType.METHOD, insertionBegin, insertionEnd, rating);
		this.method = method;
		this.nameOnly = nameOnly;
	}

	@Override
	public GeneralizedExecutable getMethod() {
		return method;
	}

	@Override
	public int getCaretPositionAfterInsertion() {
		boolean hasArguments = method.getParameterTypes().length > 0 && !nameOnly;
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
		return method.toString();
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) return true;
		if (o == null || getClass() != o.getClass()) return false;
		if (!super.equals(o)) return false;
		CodeCompletionMethodImpl that = (CodeCompletionMethodImpl) o;
		/*
		 * Methods of a script have no wrapped executable. They are compared by their signature, so that completions
		 * of different runs can be equal.
		 */
		return nameOnly == that.nameOnly
			&& Objects.equals(method.getWrappedExecutable(), that.method.getWrappedExecutable())
			&& method.toString().equals(that.method.toString());
	}

	@Override
	public int hashCode() {
		return Objects.hash(super.hashCode(), method.toString(), nameOnly);
	}
}
