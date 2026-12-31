package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.Node;

/**
 * A statement whose body can contain {@code break} and {@code continue}
 */
public interface LoopNode extends StatementNode
{
	Node getBody();
}
