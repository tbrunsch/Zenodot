package dd.kms.zenodot.v2.java.impl.result.codecompletions;

import dd.kms.zenodot.v2.java.common.GeneralizedField;
import dd.kms.zenodot.v2.java.api.matching.MatchRating;
import dd.kms.zenodot.v2.java.api.result.CodeCompletionType;
import dd.kms.zenodot.v2.java.api.result.codecompletions.CodeCompletionField;
import dd.kms.zenodot.v2.java.impl.result.codecompletions.AbstractSimpleCodeCompletion;

import java.util.Objects;

class CodeCompletionFieldImpl extends AbstractSimpleCodeCompletion implements CodeCompletionField
{
	private final GeneralizedField	field;

	CodeCompletionFieldImpl(GeneralizedField field, int insertionBegin, int insertionEnd, MatchRating rating) {
		super(CodeCompletionType.FIELD, insertionBegin, insertionEnd, rating);
		this.field = field;
	}

	@Override
	public GeneralizedField getField() {
		return field;
	}

	@Override
	public String toString() {
		return field.getName();
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) return true;
		if (o == null || getClass() != o.getClass()) return false;
		if (!super.equals(o)) return false;
		CodeCompletionFieldImpl that = (CodeCompletionFieldImpl) o;
		return Objects.equals(field, that.field);
	}

	@Override
	public int hashCode() {
		return Objects.hash(super.hashCode(), field);
	}
}
