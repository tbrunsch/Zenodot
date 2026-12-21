package dd.kms.zenodot.v2.core.parselets;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;

import java.util.Collections;
import java.util.List;

/**
 * A literal with its value. The value is {@code null} for the null literal and for literals whose text
 * could not be converted (the parser then reports an error).
 */
public final class LiteralNode extends AbstractNode
{
	private final String	text;
	@Nullable
	private final Object	value;

	public LiteralNode(int start, int end, String text, @Nullable Object value) {
		super(start, end);
		this.text = text;
		this.value = value;
	}

	/**
	 * The literal as written in the source
	 */
	public String getText() {
		return text;
	}

	@Nullable
	public Object getValue() {
		return value;
	}

	@Override
	public List<Node> getChildren() {
		return Collections.emptyList();
	}

	@Override
	public String toString() {
		return "Literal " + text;
	}
}
