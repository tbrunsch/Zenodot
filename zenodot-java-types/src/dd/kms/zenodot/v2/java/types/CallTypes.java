package dd.kms.zenodot.v2.java.types;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The types of the parameters and of the result of a call. For a call of a generic method, they can contain open type
 * variables (see {@link TypeInference}).
 */
public final class CallTypes
{
	private final List<JavaType>	parameterTypes;
	private final JavaType			returnType;
	private final boolean			generic;

	/**
	 * @param generic	whether the types can contain open type variables
	 */
	CallTypes(List<JavaType> parameterTypes, JavaType returnType, boolean generic) {
		this.parameterTypes = Collections.unmodifiableList(new ArrayList<>(parameterTypes));
		this.returnType = returnType;
		this.generic = generic;
	}

	public CallTypes(List<JavaType> parameterTypes, JavaType returnType) {
		this(parameterTypes, returnType, false);
	}

	public List<JavaType> getParameterTypes() {
		return parameterTypes;
	}

	public JavaType getReturnType() {
		return returnType;
	}

	/**
	 * Returns whether the types depend on type variables that are inferred for each call
	 */
	public boolean isGeneric() {
		return generic;
	}

	/**
	 * Returns the types with everything replaced that is known about the open type variables
	 */
	public CallTypes close() {
		List<JavaType> closedParameterTypes = new ArrayList<>();
		for (JavaType parameterType : parameterTypes) {
			closedParameterTypes.add(TypeInference.getType(parameterType));
		}
		return new CallTypes(closedParameterTypes, TypeInference.getType(returnType), false);
	}
}
