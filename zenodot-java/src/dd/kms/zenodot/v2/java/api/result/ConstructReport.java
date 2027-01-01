package dd.kms.zenodot.v2.java.api.result;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.core.access.Tags;
import dd.kms.zenodot.v2.core.parser.Diagnostic;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The constructs a text uses, as far as the analysis has found them. A host can check them before it evaluates the text, e.g. to ask the user:
 * <pre>
 * ConstructReport report = parser.getConstructs(script);
 * if (!report.isComplete() || report.getTags().contains("file modification")) {
 *     // ask the user
 * }
 * </pre>
 * For code and for expressions under static typing, the evaluation uses exactly the reported methods, constructors and
 * fields. For expressions under mixed and dynamic typing, it selects them again by the runtime types, which may yield an
 * overriding method or another overload. Only an {@link dd.kms.zenodot.v2.core.access.AccessListener} sees these.
 */
public final class ConstructReport
{
	private final List<ConstructUse>	uses;
	private final List<Diagnostic>		errors;
	private final boolean				unresolvedUntilRuntime;
	private final Tags					tags;

	/**
	 * @param tags	the tags of the parser, which know the relations between them
	 */
	public ConstructReport(List<ConstructUse> uses, List<Diagnostic> errors, boolean unresolvedUntilRuntime, Tags tags) {
		this.uses = ImmutableList.copyOf(uses);
		this.errors = ImmutableList.copyOf(errors);
		this.unresolvedUntilRuntime = unresolvedUntilRuntime;
		this.tags = tags;
	}

	/**
	 * The uses of packages, classes, fields, methods, constructors and node classes of extensions, tagged or not, with
	 * their source range and tags. Calling a constructor is also an access to its class. Like other accesses that are caused by an access, it follows
	 * that one, and {@link ConstructUse#getCause()} returns it.
	 */
	public List<ConstructUse> getUses() {
		return uses;
	}

	/**
	 * The tags of everything the text reads, writes or calls, plus all tags they belong to. Classes and packages that are only named do not
	 * count, because this does nothing. Tags may be missing if the report is not {@link #isComplete() complete}.
	 */
	public Set<String> getTags() {
		Set<String> directTags = new LinkedHashSet<>();
		for (ConstructUse use : uses) {
			if (use.getKind() != AccessKind.REFERENCE) {
				directTags.addAll(use.getTags());
			}
		}
		return tags.getEffectiveTags(directTags);
	}

	/**
	 * The errors in the text, sorted like {@link dd.kms.zenodot.v2.java.api.ParseException#getErrors()}. Uses in a
	 * statement with an error may be missing.
	 */
	public List<Diagnostic> getErrors() {
		return errors;
	}

	/**
	 * Returns false if uses may be missing, because the text has errors, because a member of an expression can,
	 * under dynamic typing, only be resolved when the expression is evaluated, or because the target of an access is not known before
	 * (see {@link dd.kms.zenodot.v2.core.access.UnknownTarget})
	 */
	public boolean isComplete() {
		return errors.isEmpty() && !unresolvedUntilRuntime;
	}

	@Override
	public String toString() {
		return uses + (isComplete() ? "" : " (incomplete, errors: " + errors + ")");
	}
}
