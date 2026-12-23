package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.impl.common.AbstractGeneralizedExecutable;
import dd.kms.zenodot.v2.java.syntax.nodes.MethodDeclarationNode;
import dd.kms.zenodot.v2.java.syntax.nodes.MethodParameterNode;

import java.lang.reflect.Executable;
import java.util.List;
import java.util.Set;

/**
 * A method declared in a script with its resolved signature. It holds no state of a run, because the
 * {@link ResolutionCache} keeps the selected overloads for later runs.
 */
final class ScriptMethod extends AbstractGeneralizedExecutable
{
	final MethodDeclarationNode	declaration;
	private final Class<?>		returnType;
	private final Class<?>[]	parameterTypes;

	/**
	 * The names of the script variables declared before the method in the text. The body sees only these.
	 */
	final Set<String>			precedingVariables;

	ScriptMethod(MethodDeclarationNode declaration, Class<?> returnType, Class<?>[] parameterTypes, Set<String> precedingVariables) {
		this.declaration = declaration;
		this.returnType = returnType;
		this.parameterTypes = parameterTypes;
		this.precedingVariables = precedingVariables;
	}

	@Override
	@Nullable
	public Executable getWrappedExecutable() {
		return null;
	}

	@Override
	public String getName() {
		return declaration.getName().getName();
	}

	@Override
	public Class<?>[] getParameterTypes() {
		return parameterTypes.clone();
	}

	@Override
	public boolean isVarArgs() {
		List<MethodParameterNode> parameters = declaration.getParameters();
		return !parameters.isEmpty() && parameters.get(parameters.size() - 1).isVarArgs();
	}

	@Override
	public Class<?> getReturnType() {
		return returnType;
	}

	@Override
	public boolean isInstanceMethod() {
		return false;
	}
}
