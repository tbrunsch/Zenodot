package dd.kms.zenodot.v2.java.impl.matching;

import dd.kms.zenodot.v2.java.common.RegexUtils;
import dd.kms.zenodot.v2.java.api.matching.MatchRating;
import dd.kms.zenodot.v2.java.api.matching.StringMatch;
import dd.kms.zenodot.v2.java.api.matching.TypeMatch;
import dd.kms.zenodot.v2.java.impl.common.Conversions;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Utility class for rating matches
 */
public class MatchRatings
{
	public static MatchRating create(StringMatch stringMatch, TypeMatch typeMatch, boolean accessDiscouraged) {
		return new dd.kms.zenodot.v2.java.impl.matching.MatchRatingImpl(stringMatch, typeMatch, accessDiscouraged);
	}

	/*
	 * String Comparison
	 */
	public static StringMatch rateStringMatch(String expected, String actual) {
		if (actual.equals(expected)) {
			return StringMatch.FULL;
		} else if (expected.isEmpty()) {
			return actual.isEmpty() ? StringMatch.FULL : StringMatch.PREFIX;
		} else {
			String actualLowerCase = actual.toLowerCase();
			String expectedLowerCase = expected.toLowerCase();
			if (actualLowerCase.equals(expectedLowerCase)) {
				return StringMatch.FULL_IGNORE_CASE;
			} else if (actual.startsWith(expected)) {
				return StringMatch.PREFIX;
			} else if (WildcardPatternGenerator.generate(expected).matcher(actual).matches()) {
				return StringMatch.WILDCARD;
			} else if (actualLowerCase.startsWith(expectedLowerCase)) {
				return StringMatch.PREFIX_IGNORE_CASE;
			} else if (expected.startsWith(actual)) {
				return StringMatch.INVERSE_PREFIX;
			} else if (expectedLowerCase.startsWith(actualLowerCase)) {
				return StringMatch.INVERSE_PREFIX_IGNORE_CASE;
			} else {
				return StringMatch.NONE;
			}
		}
	}

	/*
	 * Type Comparison
	 */
	public static TypeMatch worstOf(TypeMatch m1, TypeMatch m2) {
		return m1.compareTo(m2) <= 0 ? m2 : m1;
	}

	public static MatchRating bestOf(MatchRating m1, MatchRating m2) {
		return m1.compareTo(m2) <= 0 ? m1 : m2;
	}

	public static TypeMatch rateTypeMatch(Class<?> expectedClass, Class<?> actualClass) {
		if (expectedClass == null) {
			// no expectations
			return TypeMatch.FULL;
		}

		if (actualClass == null) {
			// null object (only object without class) is convertible to any non-primitive class
			return expectedClass.isPrimitive() ? TypeMatch.NONE : TypeMatch.INHERITANCE;
		}

		if (actualClass == expectedClass) {
			return TypeMatch.FULL;
		}

		if (!Conversions.isConvertible(actualClass, expectedClass)) {
			return TypeMatch.NONE;
		}

		if (expectedClass.isPrimitive()) {
			return actualClass.isPrimitive()
				? TypeMatch.WIDENING	// int -> double
				: TypeMatch.BOXED;		// Integer -> int or Integer -> double
		}
		return actualClass.isPrimitive()
			? TypeMatch.BOXED			// int -> Integer or int -> Number
			: TypeMatch.INHERITANCE;	// ArrayList -> List
	}

	private static class WildcardPatternGenerator
	{
		private static String	WILDCARD_STRING;	// caches last wildcard string
		private static Pattern	PATTERN;

		static Pattern generate(String wildcardString) {
			if (!Objects.equals(wildcardString, WILDCARD_STRING)) {
				WILDCARD_STRING = wildcardString;
				PATTERN = RegexUtils.createRegexForWildcardString(wildcardString);
			}
			return PATTERN;
		}
	}
}
