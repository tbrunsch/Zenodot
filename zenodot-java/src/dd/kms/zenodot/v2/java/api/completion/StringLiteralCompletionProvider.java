package dd.kms.zenodot.v2.java.api.completion;

import dd.kms.zenodot.v2.java.api.matching.MatchRating;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.CompletionMode;
import dd.kms.zenodot.v2.java.impl.result.codecompletions.CodeCompletionStringLiteralImpl;

import java.util.List;

/**
 * Provides completions for a string literal that is the argument of a certain executable, e.g. file paths
 * for {@code new File("...")}. Register it with
 * {@link dd.kms.zenodot.v2.java.api.ResolverBuilder#stringLiteralCompletionProvider}.
 */
@FunctionalInterface
public interface StringLiteralCompletionProvider
{
	/**
	 * Creates a completion that replaces the text of a string literal (or a part of it) by {@code string}.
	 * {@code textToDisplay} is shown in the list of completions, e.g. only a file name instead of a whole path.
	 */
	static CodeCompletion createCompletion(String string, int insertionBegin, int insertionEnd, MatchRating rating, String textToDisplay) {
		return new CodeCompletionStringLiteralImpl(string, insertionBegin, insertionEnd, rating, textToDisplay);
	}

	List<? extends CodeCompletion> getCodeCompletions(CompletionInfo completionInfo, CompletionMode completionMode, CallerContext callerContext);
}
