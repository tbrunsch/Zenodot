package dd.kms.zenodot.v2.java.api.completion;

import dd.kms.zenodot.v2.java.api.matching.MatchRating;
import dd.kms.zenodot.v2.java.api.matching.StringMatch;
import dd.kms.zenodot.v2.java.api.matching.TypeMatch;
import dd.kms.zenodot.v2.java.impl.matching.MatchRatings;

/**
 * Rates completions the same way as the built-in completion providers. Extensions use it so that their
 * completions are sorted consistently with the others.
 */
public final class CompletionRatings
{
	private CompletionRatings() {}

	/**
	 * Rates how well {@code candidate} matches the text the user has typed so far. Besides prefixes, this
	 * also considers wildcards (e.g. {@code CM} matches {@code ComponentManager} and {@code Component Manager}).
	 */
	public static StringMatch rateStringMatch(String typedText, String candidate) {
		return MatchRatings.rateStringMatch(typedText, candidate);
	}

	public static MatchRating rate(String typedText, String candidate, TypeMatch typeMatch) {
		return MatchRatings.create(rateStringMatch(typedText, candidate), typeMatch, false);
	}
}
