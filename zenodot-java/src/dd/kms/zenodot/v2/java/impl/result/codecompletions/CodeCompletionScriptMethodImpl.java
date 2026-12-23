package dd.kms.zenodot.v2.java.impl.result.codecompletions;

import dd.kms.zenodot.v2.java.api.matching.MatchRating;
import dd.kms.zenodot.v2.java.api.result.CodeCompletionType;

import java.util.Objects;

/**
 * A method declared in the script. It is no
 * {@link dd.kms.zenodot.v2.java.api.result.codecompletions.CodeCompletionMethod}, because no
 * {@link java.lang.reflect.Method} exists for it.
 */
class CodeCompletionScriptMethodImpl extends AbstractCodeCompletion
{
	private final String	methodName;
	private final String	signature;
	private final boolean	hasParameters;

	CodeCompletionScriptMethodImpl(String methodName, String signature, boolean hasParameters, int insertionBegin, int insertionEnd, MatchRating rating) {
		super(CodeCompletionType.METHOD, insertionBegin, insertionEnd, rating);
		this.methodName = methodName;
		this.signature = signature;
		this.hasParameters = hasParameters;
	}

	@Override
	public int getCaretPositionAfterInsertion() {
		return getInsertionBegin() + (hasParameters ? methodName.length() + 1 : getTextToInsert().length());
	}

	@Override
	public String getTextToInsert() {
		return methodName + "()";
	}

	@Override
	public String toString() {
		return signature;
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) return true;
		if (o == null || getClass() != o.getClass()) return false;
		if (!super.equals(o)) return false;
		return signature.equals(((CodeCompletionScriptMethodImpl) o).signature);
	}

	@Override
	public int hashCode() {
		return Objects.hash(super.hashCode(), signature);
	}
}
