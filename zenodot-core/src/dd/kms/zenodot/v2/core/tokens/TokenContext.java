package dd.kms.zenodot.v2.core.tokens;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The token rules that apply at a certain position of the text, together with the trivia rules (whitespace,
 * comments) that are skipped before each token. A grammar has a default context. A parselet can ask for a
 * token in another context, e.g. to read a special kind of literal.
 */
public final class TokenContext
{
	private final List<TokenRule>	triviaRules;
	private final List<TokenRule>	tokenRules;

	public TokenContext(List<TokenRule> triviaRules, List<TokenRule> tokenRules) {
		this.triviaRules = Collections.unmodifiableList(new ArrayList<>(triviaRules));
		this.tokenRules = Collections.unmodifiableList(new ArrayList<>(tokenRules));
	}

	public List<TokenRule> getTriviaRules() {
		return triviaRules;
	}

	public List<TokenRule> getTokenRules() {
		return tokenRules;
	}
}
