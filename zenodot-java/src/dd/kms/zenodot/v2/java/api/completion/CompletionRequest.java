package dd.kms.zenodot.v2.java.api.completion;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.java.api.eval.EvaluationContext;
import dd.kms.zenodot.v2.java.api.eval.Expectation;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.api.settings.CompletionMode;

/**
 * Everything a {@link CompletionProvider} needs to know: where the caret is, which text to complete and in
 * which context.
 */
public final class CompletionRequest
{
	/**
	 * What the completed name may be. Name contexts are compared by identity: two contexts with the same name are
	 * different contexts. An extension that completes names in a syntax of its own can create a context, pass it
	 * to {@link EvaluationContext#completeIfTarget(Node, Value, Expectation, NameContext)} and register a
	 * completion provider that handles it. The completion provider of Java names returns nothing for contexts it
	 * does not know.
	 */
	public static final class NameContext
	{
		/**
		 * an expression: variables, fields, methods, classes, packages, keywords
		 */
		public static final NameContext	EXPRESSION			= new NameContext("expression");

		/**
		 * a type, e.g. in a declaration or after {@code new}: classes and packages
		 */
		public static final NameContext	TYPE				= new NameContext("type");

		/**
		 * a package name: packages only
		 */
		public static final NameContext	PACKAGE				= new NameContext("package");

		/**
		 * the name after {@code ::} in a method reference: methods, and {@code new} after a type
		 */
		public static final NameContext	METHOD_REFERENCE	= new NameContext("method reference");

		/**
		 * a part of the name in an {@code import}: packages, classes, member types, and {@code *} after a package
		 * or a class
		 */
		public static final NameContext	IMPORT				= new NameContext("import");

		/**
		 * a part of the name in an {@code import static}: packages, classes, and after a class its static members
		 * and {@code *}
		 */
		public static final NameContext	STATIC_IMPORT		= new NameContext("static import");

		private final String	name;

		public NameContext(String name) {
			this.name = name;
		}

		public String getName() {
			return name;
		}

		@Override
		public String toString() {
			return name;
		}
	}

	private final Node				node;
	private final EvaluationContext	context;
	private final int				caretPosition;
	@Nullable
	private final Value				qualifier;
	private final Expectation		expectation;
	private final NameContext		nameContext;

	public CompletionRequest(Node node, EvaluationContext context, int caretPosition, @Nullable Value qualifier, Expectation expectation, NameContext nameContext) {
		this.node = node;
		this.context = context;
		this.caretPosition = caretPosition;
		this.qualifier = qualifier;
		this.expectation = expectation;
		this.nameContext = nameContext;
	}

	public Node getNode() {
		return node;
	}

	public EvaluationContext getContext() {
		return context;
	}

	public int getCaretPosition() {
		return caretPosition;
	}

	/**
	 * The value of the qualifier, e.g. of {@code a} when completing {@code a.b}, or {@code null} for
	 * unqualified names
	 */
	@Nullable
	public Value getQualifier() {
		return qualifier;
	}

	public Expectation getExpectation() {
		return expectation;
	}

	public NameContext getNameContext() {
		return nameContext;
	}

	public CompletionMode getCompletionMode() {
		return context.getSettings().getCompletionMode();
	}

	/**
	 * Information about the node's text as token
	 */
	public CompletionInfo getCompletionInfo() {
		return new CompletionInfo(context.getText(), caretPosition, node.getStart(), node.getEnd(), node.getStart(), node.getEnd());
	}

	public int getInsertionBegin() {
		CompletionInfo info = getCompletionInfo();
		return getCompletionMode().getInsertionBegin(info.getTokenStartPosition(), info.getTokenTextStartPosition());
	}

	public int getInsertionEnd() {
		CompletionInfo info = getCompletionInfo();
		return getCompletionMode().getInsertionEnd(caretPosition, info.getTokenTextEndPosition(), info.getTokenEndPosition());
	}

	/**
	 * The text to complete as defined by the completion mode: the node's text up to the caret or the whole
	 * text of the node
	 */
	public String getTextToComplete() {
		CompletionInfo info = getCompletionInfo();
		return getCompletionMode().getTextToComplete(info.getTokenTextUntilCaret(), info.getTokenText());
	}
}
