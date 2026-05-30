package dd.kms.zenodotx.newconcept;

import com.google.common.base.Preconditions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public abstract class AbstractNode implements Node
{
	private Node				parent;
	private final List<Node>	children	= new ArrayList<>();

	@Override
	public List<Node> getChildren() {
		return Collections.unmodifiableList(children);
	}

	@Override
	public void addChild(Node child) {
		children.add(child);
	}

	@Override
	public void removeChild(Node child) {
		Preconditions.checkState(children.remove(child), "Cannot remove child because it does not exist");
	}

	@Override
	public Node getParent() {
		return parent;
	}

	@Override
	public void setParent(Node parent) {
		Preconditions.checkState(parent == null, "There is already a parent set");
		this.parent = parent;
	}

	@Override
	public void clearParent() {
		this.parent = null;
	}
}
