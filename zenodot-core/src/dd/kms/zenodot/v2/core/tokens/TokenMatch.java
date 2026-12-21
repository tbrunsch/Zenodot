package dd.kms.zenodot.v2.core.tokens;

import dd.kms.zenodot.v2.core.common.Nullable;

/**
 * Result of a successful {@link TokenRule#match(CharSequence, int)}: the end of the matched text and an
 * optional error. A token rule may accept faulty text (e.g. an unterminated string literal) in order to
 * keep the token together. It then reports the problem as error. The flag {@code incomplete} says that
 * the text ended before the token was complete. Code completion ignores such errors because the user is
 * still typing.
 */
public final class TokenMatch
{
	public static TokenMatch of(int end) {
		return new TokenMatch(end, null, false);
	}

	public static TokenMatch withError(int end, String error, boolean incomplete) {
		return new TokenMatch(end, error, incomplete);
	}

	private final int		end;
	@Nullable
	private final String	error;
	private final boolean	incomplete;

	private TokenMatch(int end, @Nullable String error, boolean incomplete) {
		this.end = end;
		this.error = error;
		this.incomplete = incomplete;
	}

	public int getEnd() {
		return end;
	}

	@Nullable
	public String getError() {
		return error;
	}

	public boolean isIncomplete() {
		return incomplete;
	}
}
