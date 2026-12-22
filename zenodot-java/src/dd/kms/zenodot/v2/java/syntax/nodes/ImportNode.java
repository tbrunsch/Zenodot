package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * {@code import a.b.C;}, {@code import a.b.*;}, {@code import static a.b.C.m;} or {@code import static a.b.C.*;}
 */
public final class ImportNode extends AbstractNode
{
	private final boolean			isStatic;
	private final List<NameNode>	nameParts;
	private final boolean			onDemand;

	public ImportNode(int start, int end, boolean isStatic, List<NameNode> nameParts, boolean onDemand) {
		super(start, end);
		this.isStatic = isStatic;
		this.nameParts = Collections.unmodifiableList(new ArrayList<>(nameParts));
		this.onDemand = onDemand;
	}

	public boolean isStatic() {
		return isStatic;
	}

	/**
	 * The parts of the imported name without the trailing {@code *} of an import on demand
	 */
	public List<NameNode> getNameParts() {
		return nameParts;
	}

	/**
	 * Returns whether the import ends with {@code .*}
	 */
	public boolean isOnDemand() {
		return onDemand;
	}

	@Override
	public List<Node> getChildren() {
		return children(nameParts);
	}
}
