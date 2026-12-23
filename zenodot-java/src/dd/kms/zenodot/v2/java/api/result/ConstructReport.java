package dd.kms.zenodot.v2.java.api.result;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.core.parser.Diagnostic;

import java.util.List;

/**
 * The constructs a text uses, as far as the analysis has found them. A host can check them, e.g. against a list of
 * allowed constructs, before it evaluates the text. Such a check must reject a report that is not
 * {@link #isComplete() complete}.<br>
 * <br>
 * For code and for expressions under static typing, the evaluation uses exactly the reported methods, constructors and
 * fields. For expressions under mixed and dynamic typing, it selects them again by the runtime types, which may yield an
 * overriding method or another overload. Only an {@link dd.kms.zenodot.v2.core.access.AccessListener} sees these.
 */
public final class ConstructReport
{
	private final List<ConstructUse>	uses;
	private final List<Diagnostic>		errors;
	private final boolean				unresolvedUntilRuntime;

	public ConstructReport(List<ConstructUse> uses, List<Diagnostic> errors, boolean unresolvedUntilRuntime) {
		this.uses = ImmutableList.copyOf(uses);
		this.errors = ImmutableList.copyOf(errors);
		this.unresolvedUntilRuntime = unresolvedUntilRuntime;
	}

	/**
	 * The uses of packages, classes, fields, methods, constructors and node classes of extensions, tagged or not, with
	 * their source range and tags
	 */
	public List<ConstructUse> getUses() {
		return uses;
	}

	/**
	 * The errors in the text, sorted like {@link dd.kms.zenodot.v2.java.api.ParseException#getErrors()}. Uses in a
	 * statement with an error may be missing.
	 */
	public List<Diagnostic> getErrors() {
		return errors;
	}

	/**
	 * Returns false if uses may be missing, because the text has errors or because a member of an expression can,
	 * under dynamic typing, only be resolved when the expression is evaluated
	 */
	public boolean isComplete() {
		return errors.isEmpty() && !unresolvedUntilRuntime;
	}

	@Override
	public String toString() {
		return uses + (isComplete() ? "" : " (incomplete, errors: " + errors + ")");
	}
}
