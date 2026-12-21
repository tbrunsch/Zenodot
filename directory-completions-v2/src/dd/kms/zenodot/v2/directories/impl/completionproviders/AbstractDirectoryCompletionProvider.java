package dd.kms.zenodot.v2.directories.impl.completionproviders;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.api.completion.CallerContext;
import dd.kms.zenodot.v2.java.api.completion.CompletionInfo;
import dd.kms.zenodot.v2.java.api.completion.CompletionRatings;
import dd.kms.zenodot.v2.java.api.completion.StringLiteralCompletionProvider;
import dd.kms.zenodot.v2.java.api.matching.MatchRating;
import dd.kms.zenodot.v2.java.api.matching.TypeMatch;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.CompletionMode;

import java.util.ArrayList;
import java.util.List;

public abstract class AbstractDirectoryCompletionProvider<P> implements StringLiteralCompletionProvider
{
	@Nullable
	protected abstract P doGetParent(@Nullable String parentPath, CallerContext callerContext) throws Exception;

	protected abstract List<CodeCompletion> doGetCodeCompletions(NullableOptional<P> parent, ChildCompletionInfo childCompletionInfo, CompletionMode completionMode, CallerContext callerContext);
	protected abstract List<CodeCompletion> doGetFavoriteCompletions(NullableOptional<P> parent, ChildCompletionInfo childCompletionInfo, CompletionMode completionMode, CallerContext callerContext);

	protected CodeCompletion createCodeCompletion(String childName, ChildCompletionInfo childCompletionInfo, CompletionMode completionMode) {
		return createCodeCompletion(childName, childCompletionInfo, completionMode, childName);
	}

	protected CodeCompletion createCodeCompletion(String childName, ChildCompletionInfo childCompletionInfo, CompletionMode completionMode, String childNameToDisplay) {
		String expectedChildName = completionMode.getTextToComplete(childCompletionInfo.getTokenTextUntilCaret(), childCompletionInfo.getTokenText());
		MatchRating rating = CompletionRatings.rate(expectedChildName, childName, TypeMatch.NONE);
		int insertionBegin = completionMode.getInsertionBegin(childCompletionInfo.getTokenStartPosition(), childCompletionInfo.getTokenTextStartPosition());
		int insertionEnd = completionMode.getInsertionEnd(childCompletionInfo.getCaretPosition(), childCompletionInfo.getTokenTextEndPosition(), childCompletionInfo.getTokenEndPosition());
		return StringLiteralCompletionProvider.createCompletion(childName, insertionBegin, insertionEnd, rating, childNameToDisplay);
	}

	protected String escapeBackslashs(String string) {
		return string != null ? string.replace("\\", "\\\\") : null;
	}

	@Override
	public List<? extends CodeCompletion> getCodeCompletions(CompletionInfo completionInfo, CompletionMode completionMode, CallerContext callerContext) {
		ChildCompletionInfo childCompletionInfo = new ChildCompletionInfo(completionInfo);
		NullableOptional<P> parent;
		try {
			parent = NullableOptional.of(doGetParent(childCompletionInfo.getParentPath(), callerContext));
		} catch (Exception e) {
			parent = NullableOptional.empty();
		}
		List<CodeCompletion> codeCompletions = doGetCodeCompletions(parent, childCompletionInfo, completionMode, callerContext);
		boolean suggestOnlyDirectChildren = childCompletionInfo.hasSeparatorAfterCaret();
		List<CodeCompletion> favoriteCompletions = suggestOnlyDirectChildren
			? ImmutableList.of()
			: doGetFavoriteCompletions(parent, childCompletionInfo, completionMode, callerContext);
		if (favoriteCompletions.isEmpty()) {
			return codeCompletions;
		}
		List<CodeCompletion> combinedCompletions = new ArrayList<>();
		combinedCompletions.addAll(codeCompletions);
		combinedCompletions.addAll(favoriteCompletions);
		return combinedCompletions;
	}

	protected static boolean isSeparator(char c) {
		return c == '/' || c == '\\';
	}

	/**
	 * The completion info we get by Zenodot refers to the whole path string. However,
	 * we do not want to complete the whole path, but only the child the caret
	 * is currently on. This class represents this part of the full path.
	 */
	static class ChildCompletionInfo
	{
		private final CompletionInfo	fullPathCompletionInfo;
		private final String			parentPath;
		private final int				childBeginPos;
		private final int				childEndPos;
		private final boolean			separatorAfterCaret;

		ChildCompletionInfo(CompletionInfo fullPathCompletionInfo) {
			this.fullPathCompletionInfo = fullPathCompletionInfo;

			String text = fullPathCompletionInfo.getTokenText();
			int relativeCaretPosition = fullPathCompletionInfo.getCaretPosition() - fullPathCompletionInfo.getTokenTextStartPosition();
			int separatorPos = relativeCaretPosition - 1;
			while (separatorPos >= 0 && !isSeparator(text.charAt(separatorPos))) {
				separatorPos--;
			}
			if (separatorPos >= 0) {
				childBeginPos = separatorPos + 1;
				parentPath = text.substring(0, childBeginPos);
			} else {
				childBeginPos = 0;
				parentPath = null;
			}

			separatorPos = relativeCaretPosition;
			while (separatorPos < text.length() && !isSeparator(text.charAt(separatorPos))) {
				separatorPos++;
			}
			childEndPos = separatorPos;
			separatorAfterCaret = childEndPos < text.length();
		}

		String getParentPath() {
			return parentPath;
		}

		boolean hasSeparatorAfterCaret() {
			return separatorAfterCaret;
		}

		public int getTokenStartPosition() {
			return childBeginPos == 0
				? fullPathCompletionInfo.getTokenStartPosition()
				: getTokenTextStartPosition();
		}

		public int getTokenEndPosition() {
			return separatorAfterCaret
				? fullPathCompletionInfo.getTokenEndPosition()
				: getTokenTextEndPosition();
		}

		public int getTokenTextStartPosition() {
			return fullPathCompletionInfo.getTokenTextStartPosition() + childBeginPos;
		}

		public int getTokenTextEndPosition() {
			return fullPathCompletionInfo.getTokenTextStartPosition() + childEndPos;
		}

		public int getCaretPosition() {
			return fullPathCompletionInfo.getCaretPosition();
		}

		public String getTokenTextUntilCaret() {
			return fullPathCompletionInfo.getTokenTextUntilCaret().substring(childBeginPos);
		}

		public String getTokenText() {
			return fullPathCompletionInfo.getTokenText().substring(childBeginPos, childEndPos);

		}
	}
}
