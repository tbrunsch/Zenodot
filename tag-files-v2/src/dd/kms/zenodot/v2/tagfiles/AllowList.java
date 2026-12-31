package dd.kms.zenodot.v2.tagfiles;

import dd.kms.zenodot.v2.core.access.Access;
import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.core.parser.Diagnostic;
import dd.kms.zenodot.v2.java.api.JavaParser;
import dd.kms.zenodot.v2.java.api.ResolverBuilder;
import dd.kms.zenodot.v2.java.api.ZenodotExtension;
import dd.kms.zenodot.v2.java.api.result.ConstructReport;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Denies all accesses except those to constructs with a certain tag. Example:
 * <pre>
 * AllowList allowList = AllowList.forTag("allowed");
 * ParserSettings settings = ParserSettingsBuilder.create()
 *     .extension(JavaTagFile.load(path))
 *     .extension(allowList)
 *     .build();
 * CodeParser parser = Parsers.createCodeParser(settings);
 * if (allowList.check(parser, script).isEmpty()) {
 *     parser.evaluate(script);
 * }
 * </pre>
 * As an extension, the allow list denies accesses while a script is running. The {@link #check(JavaParser, String) check} finds them before,
 * without executing the script. It does not replace the extension: only the extension sees what really happens.<br>
 * <br>
 * A construct is allowed if it has the tag, or if one of its tags belongs to it, directly or indirectly. The tags come from the settings of the
 * parser, no matter whether from a {@link JavaTagFile} or from {@code ParserSettingsBuilder.tag()}. An allow list is no sandbox: an allowed
 * method can do anything.
 */
public final class AllowList implements ZenodotExtension
{
	private final String	tag;

	private AllowList(String tag) {
		this.tag = Objects.requireNonNull(tag);
	}

	public static AllowList forTag(String tag) {
		return new AllowList(tag);
	}

	public String getTag() {
		return tag;
	}

	@Override
	public void configure(GrammarBuilder grammar, ResolverBuilder resolver) {
		resolver.accessListener(this::denyIfNotAllowed);
	}

	private void denyIfNotAllowed(Access access) {
		if (!access.getTags(true).contains(tag)) {
			throw new SecurityException(getMessage(access.getConstruct()));
		}
	}

	/**
	 * See {@link #check(JavaParser, String, Object)}
	 */
	public List<Diagnostic> check(JavaParser parser, String text) {
		return check(parser, text, null);
	}

	/**
	 * Checks a text without executing it. Returns an empty list if nothing speaks against executing it. Otherwise, the list contains all errors in the
	 * text and all accesses that are not allowed. A text with an error is never accepted, because it could hide accesses. The same holds for
	 * expressions under dynamic typing with members that can only be found when the expression is evaluated.<br>
	 * <br>
	 * The check only knows declared types. If {@code toString()} is only allowed for channels, then {@code Object o = channel; o.toString();}
	 * is reported.
	 *
	 * @param thisValue	the object the text refers to by {@code this}, or {@code null}
	 * @throws dd.kms.zenodot.v2.core.eval.ExecutionAbortedError if the timeout has been exceeded or the thread has been interrupted
	 */
	public List<Diagnostic> check(JavaParser parser, String text, @Nullable Object thisValue) {
		ConstructReport report = parser.getConstructs(text, thisValue);
		List<Diagnostic> problems = new ArrayList<>(report.getErrors());
		for (ConstructUse use : report.getUses()) {
			// naming a class or package does nothing
			if (use.getKind() != AccessKind.REFERENCE && !parser.getTags().getEffectiveTags(use.getTags()).contains(tag)) {
				problems.add(Diagnostic.semanticError(use.getStart(), use.getEnd(), getMessage(use.getConstruct())));
			}
		}
		if (problems.isEmpty() && !report.isComplete()) {
			problems.add(Diagnostic.semanticError(0, text.length(), "Some members can only be found when the text is evaluated, so it cannot be checked"));
		}
		return problems;
	}

	private static String getMessage(Object construct) {
		return construct + " is not allowed";
	}
}
