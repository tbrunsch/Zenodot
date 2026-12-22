package dd.kms.zenodot.v2.core.parser;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.util.Collection;
import java.util.Comparator;

/**
 * Selects the error to report from all syntax and semantic errors
 */
public final class Diagnostics
{
	/**
	 * Order of reporting: the error that starts furthest left comes first. At the same position, a semantic or
	 * evaluation error wins over a syntax error, because it usually explains why the parser failed.
	 */
	public static final Comparator<Diagnostic>	REPORTING_ORDER	= Comparator.comparingInt(Diagnostic::getStart)
		.thenComparing(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.SYNTAX ? 1 : 0);

	/**
	 * Returns the error to report, or {@code null} if there are no errors.<br>
	 * <br>
	 * Example: In {@code a.b.c!}, where {@code a.b} does not exist, there is a syntax error at {@code !}
	 * (position 5) and a semantic error at {@code b} (position 2). Reported is the semantic error.
	 */
	@Nullable
	public static Diagnostic selectReported(Collection<Diagnostic> diagnostics) {
		return diagnostics.stream().min(REPORTING_ORDER).orElse(null);
	}
}
