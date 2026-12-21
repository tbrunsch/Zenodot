package dd.kms.zenodot.v2.java.api.completion;

import dd.kms.zenodot.v2.java.api.matching.MatchRating;
import dd.kms.zenodot.v2.java.api.result.CodeCompletionType;
import dd.kms.zenodot.v2.java.impl.result.codecompletions.AbstractSimpleCodeCompletion;

import java.util.Objects;

/**
 * A completion that inserts a fixed text. Extensions may use it directly or derive from it to deliver
 * additional information (e.g. the object a completion stands for).
 */
public class SimpleCodeCompletion extends AbstractSimpleCodeCompletion
{
	private final String	text;

	public SimpleCodeCompletion(CodeCompletionType type, String text, int insertionBegin, int insertionEnd, MatchRating rating) {
		super(type, insertionBegin, insertionEnd, rating);
		this.text = text;
	}

	@Override
	public String toString() {
		return text;
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) return true;
		if (o == null || getClass() != o.getClass()) return false;
		if (!super.equals(o)) return false;
		SimpleCodeCompletion that = (SimpleCodeCompletion) o;
		return Objects.equals(text, that.text);
	}

	@Override
	public int hashCode() {
		return Objects.hash(super.hashCode(), text);
	}
}
