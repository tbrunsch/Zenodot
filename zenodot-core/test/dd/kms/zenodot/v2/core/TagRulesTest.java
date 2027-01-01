package dd.kms.zenodot.v2.core;

import dd.kms.zenodot.v2.core.access.AccessDecision;
import dd.kms.zenodot.v2.core.access.TagRules;
import dd.kms.zenodot.v2.core.access.Tags;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TagRulesTest
{
	private static final Tags	TAGS	= Tags.builder()
		.relation("file read", "file access")
		.relation("file write", "file access")
		.relation("file access", "security")
		.relation("network", "security")
		// belongs to "security" directly and through "file access"
		.relation("temporary file", "security")
		.relation("temporary file", "file access")
		.build();

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		// rules                                         | tags                   | result
		"security=ASK                                    | file read              | ASK because of \"file read\" (rule for \"security\")",
		"security=ASK                                    | security               | ASK because of \"security\"",
		"security=ASK                                    | harmless               | ALLOW (no rule)",
		"security=ASK                                    | ''                     | ALLOW (no rule)",
		"network=DENY                                    | file read              | ALLOW (no rule)",
		// the most specific rule, whether it is stricter or not
		"security=ASK, file read=ALLOW                   | file read              | ALLOW because of \"file read\"",
		"security=ASK, file read=ALLOW                   | file write             | ASK because of \"file write\" (rule for \"security\")",
		"security=ALLOW, file access=DENY                | file read              | DENY because of \"file read\" (rule for \"file access\")",
		// "security" is also reached directly, but "file access" is more specific
		"security=DENY, file access=ALLOW                | temporary file         | ALLOW because of \"temporary file\" (rule for \"file access\")",
		// unrelated tags: the strictest decision, in any order
		"security=ASK, file read=ALLOW                   | file read, network     | ASK because of \"network\" (rule for \"security\")",
		"security=ASK, file read=ALLOW                   | network, file read     | ASK because of \"network\" (rule for \"security\")",
		"file access=ASK, network=DENY                   | file read, network     | DENY because of \"network\"",
		// "file access" is only the more general tag of the same access
		"security=ASK, file read=ALLOW                   | file access, file read | ALLOW because of \"file read\"",
		// a later rule replaces an earlier one
		"security=DENY, security=ALLOW                   | network                | ALLOW because of \"network\" (rule for \"security\")"
	})
	void testRules(String rules, String tags, String expectedResult) {
		TagRules.Builder builder = TagRules.builder();
		for (String rule : rules.split(", ")) {
			String[] parts = rule.trim().split("=");
			builder.rule(parts[0], AccessDecision.valueOf(parts[1]));
		}
		Set<String> directTags = new LinkedHashSet<>(Arrays.asList(tags.split(", ")));
		assertEquals(expectedResult, builder.build().apply(directTags, TAGS).toString());
	}

	@Test
	void testResultWithoutRule() {
		TagRules.Result result = TagRules.builder().build().apply(TAGS.getEffectiveTags(new LinkedHashSet<>(Arrays.asList("network"))), TAGS);
		assertEquals(AccessDecision.ALLOW, result.getDecision());
		assertNull(result.getTag());
		assertNull(result.getRuleTag());
	}
}
