package dd.kms.zenodot.v2.core.nodes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A sequence of statements. This is the root node of a text parsed with
 * {@link dd.kms.zenodot.v2.core.parser.Parser#parseStatements(dd.kms.zenodot.v2.core.grammar.Grammar, String)}.
 */
public final class SequenceNode extends AbstractNode
{
	private final List<Node>	statements;

	public SequenceNode(int start, int end, List<Node> statements) {
		super(start, end);
		this.statements = Collections.unmodifiableList(new ArrayList<>(statements));
	}

	public List<Node> getStatements() {
		return statements;
	}

	@Override
	public List<Node> getChildren() {
		return statements;
	}
}
