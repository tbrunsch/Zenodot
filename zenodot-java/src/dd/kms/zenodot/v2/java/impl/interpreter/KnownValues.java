package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.access.AccessCall;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.LiteralNode;
import dd.kms.zenodot.v2.core.parselets.ParenthesizedNode;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.impl.common.Conversions;
import dd.kms.zenodot.v2.java.common.GeneralizedExecutable;
import dd.kms.zenodot.v2.java.syntax.nodes.ClassLiteralNode;
import dd.kms.zenodot.v2.java.syntax.nodes.MethodCallNode;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Member;
import java.lang.reflect.Modifier;
import java.util.*;

/**
 * The object and the arguments of a call as far as an analysis knows them: class literals, {@code null} and {@link Constants constant
 * expressions}. All others are {@link AccessCall#UNKNOWN_VALUE}. The value of a variable of the host does not count even if it is known, because it can
 * be another one when the text is executed.
 */
final class KnownValues
{
	/**
	 * If nothing is known about a call, or for a field
	 */
	static KnownValues ofUnknownCall(Object construct) {
		int numArguments = construct instanceof Executable ? ((Executable) construct).getParameterCount() : 1;
		return new KnownValues(hasInstance(construct) ? AccessCall.UNKNOWN_VALUE : null, Collections.nCopies(numArguments, AccessCall.UNKNOWN_VALUE));
	}

	/**
	 * @param callerObject		the object the method is called on, as far as the analysis knows it
	 * @param argumentValues	contain {@code null} for lambdas and method references
	 */
	static KnownValues ofCall(Context ctx, Node callNode, GeneralizedExecutable executable, @Nullable Object callerObject, List<Node> argumentNodes, List<Value> argumentValues) {
		Node targetNode = callNode instanceof MethodCallNode ? ((MethodCallNode) callNode).getTarget() : null;
		Object instance = !hasInstance(executable.getWrappedExecutable()) ? null
			: targetNode == null ? AccessCall.UNKNOWN_VALUE
			: getKnownValue(ctx, targetNode, callerObject);
		List<Object> arguments = new ArrayList<>();
		List<Class<?>> argumentTypes = new ArrayList<>();
		for (int i = 0; i < argumentNodes.size(); i++) {
			Value value = argumentValues.get(i);
			arguments.add(value == null ? AccessCall.UNKNOWN_VALUE : getKnownValue(ctx, argumentNodes.get(i), value.getObjectOrIndeterminate()));
			argumentTypes.add(value == null ? null : ctx.getEffectiveType(value).toClass());
		}
		return new KnownValues(instance, convertArguments(executable, arguments, argumentTypes));
	}

	private static boolean hasInstance(Object construct) {
		return !(construct instanceof Member) || !(construct instanceof Constructor) && !Modifier.isStatic(((Member) construct).getModifiers());
	}

	@Nullable
	private static Object getKnownValue(Context ctx, Node node, @Nullable Object evaluatedObject) {
		if (node instanceof ParenthesizedNode) {
			return getKnownValue(ctx, ((ParenthesizedNode) node).getExpression(), evaluatedObject);
		}
		if (node instanceof ClassLiteralNode) {
			return evaluatedObject == Value.INDETERMINATE ? AccessCall.UNKNOWN_VALUE : evaluatedObject;
		}
		if (node instanceof LiteralNode && ((LiteralNode) node).getValue() == null) {
			return null;
		}
		Object constant = Constants.getValue(ctx, node);
		return constant == null ? AccessCall.UNKNOWN_VALUE : constant;
	}

	/**
	 * Returns the arguments like {@link Executables#createArgumentArray}, so that a provider gets the same as at runtime. If not all are known, then the
	 * array of a variadic parameter is not known.
	 */
	private static List<Object> convertArguments(GeneralizedExecutable executable, List<Object> arguments, List<Class<?>> argumentTypes) {
		Class<?>[] parameterTypes = executable.getParameterTypes();
		List<Object> convertedArguments = new ArrayList<>(Collections.nCopies(parameterTypes.length, AccessCall.UNKNOWN_VALUE));
		try {
			if (!arguments.contains(AccessCall.UNKNOWN_VALUE)) {
				return Arrays.asList(Executables.createArgumentArray(executable, arguments, argumentTypes));
			}
			int numFixedParameters = executable.isVarArgs() ? parameterTypes.length - 1 : parameterTypes.length;
			for (int i = 0; i < numFixedParameters; i++) {
				Object argument = arguments.get(i);
				if (argument != AccessCall.UNKNOWN_VALUE) {
					convertedArguments.set(i, Conversions.convert(argument, parameterTypes[i]));
				}
			}
		} catch (RuntimeException e) {
			// the call would fail, too. The remaining arguments stay unknown.
		}
		return convertedArguments;
	}

	@Nullable
	private final Object		instance;
	private final List<Object>	arguments;

	private KnownValues(@Nullable Object instance, List<Object> arguments) {
		this.instance = instance;
		this.arguments = arguments;
	}

	@Nullable
	Object getInstance() {
		return instance;
	}

	List<Object> getArguments() {
		return arguments;
	}
}
