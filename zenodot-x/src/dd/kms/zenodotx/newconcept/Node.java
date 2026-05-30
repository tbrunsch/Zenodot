package dd.kms.zenodotx.newconcept;

import java.util.List;

public interface Node
{
	List<Node> getChildren();
	void addChild(Node child);
	void removeChild(Node child);

	Node getParent();
	void setParent(Node parent);	// shall throw an exception if there is already a parent
	void clearParent();
}
