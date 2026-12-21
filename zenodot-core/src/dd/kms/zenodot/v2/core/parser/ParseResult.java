package dd.kms.zenodot.v2.core.parser;

import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The (possibly partial) syntax tree of a text together with the syntax errors found while parsing
 */
public final class ParseResult
{
	private final String			text;
	private final Node				root;
	private final List<Diagnostic>	syntaxErrors;

	ParseResult(String text, Node root, List<Diagnostic> syntaxErrors) {
		this.text = text;
		this.root = root;
		this.syntaxErrors = Collections.unmodifiableList(new ArrayList<>(syntaxErrors));
	}

	public String getText() {
		return text;
	}

	public Node getRoot() {
		return root;
	}

	public List<Diagnostic> getSyntaxErrors() {
		return syntaxErrors;
	}

	public boolean hasSyntaxErrors() {
		return !syntaxErrors.isEmpty();
	}
}
