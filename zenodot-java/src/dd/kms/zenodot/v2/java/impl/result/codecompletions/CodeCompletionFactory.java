package dd.kms.zenodot.v2.java.impl.result.codecompletions;

import dd.kms.zenodot.v2.java.api.matching.MatchRating;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.common.ClassInfo;
import dd.kms.zenodot.v2.java.common.GeneralizedExecutable;
import dd.kms.zenodot.v2.java.common.GeneralizedField;

public class CodeCompletionFactory
{
	public static CodeCompletion classCompletion(ClassInfo classInfo, int insertionBegin, int insertionEnd, boolean qualifiedCompletion, MatchRating rating) {
		return new CodeCompletionClassImpl(classInfo, insertionBegin, insertionEnd, qualifiedCompletion, rating);
	}

	public static CodeCompletion fieldCompletion(GeneralizedField field, int insertionBegin, int insertionEnd, MatchRating rating) {
		return new CodeCompletionFieldImpl(field, insertionBegin, insertionEnd, rating);
	}

	public static CodeCompletion keywordCompletion(String keyword, int insertionBegin, int insertionEnd, MatchRating rating) {
		return new CodeCompletionKeywordImpl(keyword, insertionBegin, insertionEnd, rating);
	}

	public static CodeCompletion methodCompletion(GeneralizedExecutable method, int insertionBegin, int insertionEnd, MatchRating rating) {
		return new CodeCompletionMethodImpl(method, insertionBegin, insertionEnd, rating);
	}

	/**
	 * A method as part of a method reference: only the name is inserted
	 */
	public static CodeCompletion methodReferenceCompletion(GeneralizedExecutable method, int insertionBegin, int insertionEnd, MatchRating rating) {
		return new CodeCompletionMethodImpl(method, insertionBegin, insertionEnd, rating, true);
	}

	public static CodeCompletion packageCompletion(String packageName, int insertionBegin, int insertionEnd, MatchRating rating) {
		return new CodeCompletionPackageImpl(packageName, insertionBegin, insertionEnd, rating);
	}

	public static CodeCompletion variableCompletion(String variableName, int insertionBegin, int insertionEnd, MatchRating rating) {
		return new CodeCompletionVariableImpl(variableName, insertionBegin, insertionEnd, rating);
	}

	public static CodeCompletion stringLiteralCompletion(String string, int insertionBegin, int insertionEnd, MatchRating rating) {
		return new CodeCompletionStringLiteralImpl(string, insertionBegin, insertionEnd, rating);
	}
}
