package dd.kms.zenodot.v2.java.syntax.nodes;

import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A method declared at the top level of a script: {@code Type name(parameter, ..., parameter) [throws Type, ...] {...}}.
 * Its modifiers have no effect, so the node does not contain them.
 */
public final class MethodDeclarationNode extends AbstractNode
{
	private final TypeNode					returnType;
	private final NameNode					name;
	private final List<MethodParameterNode>	parameters;
	private final List<TypeNode>			exceptionTypes;
	private final BlockNode					body;

	public MethodDeclarationNode(int start, int end, TypeNode returnType, NameNode name, List<MethodParameterNode> parameters, List<TypeNode> exceptionTypes, BlockNode body) {
		super(start, end);
		this.returnType = returnType;
		this.name = name;
		this.parameters = Collections.unmodifiableList(new ArrayList<>(parameters));
		this.exceptionTypes = Collections.unmodifiableList(new ArrayList<>(exceptionTypes));
		this.body = body;
	}

	public TypeNode getReturnType() {
		return returnType;
	}

	public NameNode getName() {
		return name;
	}

	public List<MethodParameterNode> getParameters() {
		return parameters;
	}

	/**
	 * The types after {@code throws}
	 */
	public List<TypeNode> getExceptionTypes() {
		return exceptionTypes;
	}

	public BlockNode getBody() {
		return body;
	}

	@Override
	public List<Node> getChildren() {
		List<Node> children = new ArrayList<>();
		children.add(returnType);
		children.add(name);
		children.addAll(parameters);
		children.addAll(exceptionTypes);
		children.add(body);
		return children;
	}
}
