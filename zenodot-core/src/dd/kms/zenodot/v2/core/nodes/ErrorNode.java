package dd.kms.zenodot.v2.core.nodes;

import java.util.Collections;
import java.util.List;

/**
 * Placeholder for a part of the tree that could not be parsed, e.g. a missing expression. The parser has
 * already reported the syntax error. An empty error node at the caret is where code completion suggests
 * the start of an expression. An error node that is not empty covers a text that could not be parsed at all.
 */
public final class ErrorNode extends AbstractNode
{
	private final String	message;

	public ErrorNode(int start, int end, String message) {
		super(start, end);
		this.message = message;
	}

	public String getMessage() {
		return message;
	}

	@Override
	public List<Node> getChildren() {
		return Collections.emptyList();
	}
}
