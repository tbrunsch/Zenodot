package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A case of a {@link SwitchNode}: {@code case label1, ..., labelN} or {@code default}, followed by
 * <ul>
 *     <li>":" and the statements up to the next case ({@link #isArrow()} is false). Execution falls through to the
 *     statements of the next case.</li>
 *     <li>"->" and an expression statement, a block or a {@code throw} statement ({@link #isArrow()} is true). The
 *     only statement is its body.</li>
 * </ul>
 */
public final class SwitchCaseNode extends AbstractNode
{
	private final List<Node>	labels;
	private final boolean		isDefault;
	private final boolean		arrow;
	private final List<Node>	statements;

	public SwitchCaseNode(int start, int end, List<Node> labels, boolean isDefault, boolean arrow, List<Node> statements) {
		super(start, end);
		this.labels = Collections.unmodifiableList(new ArrayList<>(labels));
		this.isDefault = isDefault;
		this.arrow = arrow;
		this.statements = Collections.unmodifiableList(new ArrayList<>(statements));
	}

	/**
	 * Returns the labels of a {@code case}; empty for {@code default}
	 */
	public List<Node> getLabels() {
		return labels;
	}

	public boolean isDefault() {
		return isDefault;
	}

	public boolean isArrow() {
		return arrow;
	}

	public List<Node> getStatements() {
		return statements;
	}

	@Override
	public List<Node> getChildren() {
		return children(labels, statements);
	}
}
