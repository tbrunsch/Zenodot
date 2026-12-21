package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.completion.CallerContext;
import dd.kms.zenodot.v2.java.api.completion.CompletionInfo;
import dd.kms.zenodot.v2.java.api.completion.CompletionRatings;
import dd.kms.zenodot.v2.java.api.completion.StringLiteralCompletionProvider;
import dd.kms.zenodot.v2.java.api.matching.MatchRating;
import dd.kms.zenodot.v2.java.api.matching.StringMatch;
import dd.kms.zenodot.v2.java.api.matching.TypeMatch;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.CompletionMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The string literal example of the extension guide: names of system properties for {@code System.getProperty(...)}
 */
public class StringLiteralExtensionTest
{
	private static final List<String>	PROPERTY_NAMES	= Arrays.asList("java.version", "user.dir", "user.home");

	static final class PropertyNameProvider implements StringLiteralCompletionProvider
	{
		@Override
		public List<CodeCompletion> getCodeCompletions(CompletionInfo info, CompletionMode mode, CallerContext callerContext) {
			String typedText = mode.getTextToComplete(info.getTokenTextUntilCaret(), info.getTokenText());
			int insertionBegin = mode.getInsertionBegin(info.getTokenStartPosition(), info.getTokenTextStartPosition());
			int insertionEnd = mode.getInsertionEnd(info.getCaretPosition(), info.getTokenTextEndPosition(), info.getTokenEndPosition());
			List<CodeCompletion> completions = new ArrayList<>();
			for (String name : PROPERTY_NAMES) {
				if (CompletionRatings.rateStringMatch(typedText, name) == StringMatch.NONE) {
					continue;
				}
				MatchRating rating = CompletionRatings.rate(typedText, name, TypeMatch.NONE);
				completions.add(StringLiteralCompletionProvider.createCompletion(name, insertionBegin, insertionEnd, rating, name));
			}
			return completions;
		}
	}

	@Test
	public void testCompletion() throws Exception {
		ExpressionParser parser = Parsers.createExpressionParser(ParserSettingsBuilder.create()
			.extension((grammar, resolver) -> {
				try {
					resolver.stringLiteralCompletionProvider(System.class.getMethod("getProperty", String.class), 0, new PropertyNameProvider());
				} catch (NoSuchMethodException e) {
					throw new IllegalStateException(e);
				}
			})
			.build());
		assertEquals(Arrays.asList("user.dir", "user.home"), getCompletions(parser, "System.getProperty(\"user."));
		String expression = "System.getProperty(\"user.h";
		CodeCompletion completion = parser.getCompletions(expression, expression.length(), null).get(0);
		assertEquals("System.getProperty(\"user.home", expression.substring(0, completion.getInsertionBegin()) + completion.getTextToInsert() + expression.substring(completion.getInsertionEnd()));
	}

	private static List<String> getCompletions(ExpressionParser parser, String expression) throws ParseException {
		return parser.getCompletions(expression, expression.length(), null).stream()
			.sorted(Parsers.COMPLETION_COMPARATOR)
			.map(CodeCompletion::toString)
			.collect(Collectors.toList());
	}
}
