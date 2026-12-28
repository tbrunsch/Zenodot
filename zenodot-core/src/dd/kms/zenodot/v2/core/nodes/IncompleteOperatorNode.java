package dd.kms.zenodot.v2.core.nodes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A word at the caret or at the end of the text that follows an operand and is the beginning of an infix operator that
 * consists of letters, e.g. {@code inst} in {@code s inst}. The parser has already reported the syntax
 * error. Code completion suggests the matching operators.
 */
public final class IncompleteOperatorNode extends AbstractNode
{
	private final Node			operand;
	private final String		prefix;
	private final List<String>	candidates;

	public IncompleteOperatorNode(int start, int end, Node operand, String prefix, List<String> candidates) {
		super(start, end);
		this.operand = operand;
		this.prefix = prefix;
		this.candidates = Collections.unmodifiableList(new ArrayList<>(candidates));
	}

	public Node getOperand() {
		return operand;
	}

	/**
	 * The word typed so far
	 */
	public String getPrefix() {
		return prefix;
	}

	/**
	 * The infix operators that start with the prefix
	 */
	public List<String> getCandidates() {
		return candidates;
	}

	@Override
	public List<Node> getChildren() {
		return Collections.singletonList(operand);
	}
}
