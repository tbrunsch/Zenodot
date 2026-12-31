package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;

/**
 * A variable of a run: a local variable of the script, a lambda parameter or a user variable
 */
final class LocalVariable
{
	final String				name;
	final JavaType				declaredType;

	/**
	 * The position of the declaration in the script, or -1 for user variables
	 */
	final int					declarationStart;

	/**
	 * If set, then this is only a placeholder for a script variable that has not been declared yet when this method
	 * was called
	 */
	@Nullable
	final String				calledMethod;

	/**
	 * Set for user variables in runs with side effects: the variable is read and written there, because code that the
	 * script calls can access it, too
	 */
	@Nullable
	private final Variables		userVariables;

	private final boolean		assignable;

	/**
	 * Set for a final variable without initializer in an execution. An analysis visits all branches, so it cannot tell
	 * whether the variable is assigned several times.
	 */
	private final boolean		assignableOnce;
	private boolean				assigned;

	/**
	 * The value of a constant variable (see {@link Constants}). It is known in an analysis as well.
	 */
	@Nullable
	final Object				constant;

	@Nullable
	private Object				value;

	static LocalVariable undeclared(String name, String calledMethod) {
		return new LocalVariable(name, JavaTypes.NULL_TYPE, null, false, false, null, -1, calledMethod, null);
	}

	static LocalVariable local(String name, JavaType declaredType, @Nullable Object value, boolean isFinal, int declarationStart, @Nullable Object constant) {
		return new LocalVariable(name, declaredType, value, !isFinal, false, null, declarationStart, null, constant);
	}

	/**
	 * Creates a final variable that has no initializer
	 */
	static LocalVariable blankFinal(String name, JavaType declaredType, @Nullable Object defaultValue, int declarationStart, boolean assignableOnce) {
		return new LocalVariable(name, declaredType, defaultValue, true, assignableOnce, null, declarationStart, null, null);
	}

	/**
	 * @param executeSideEffects	whether the script changes the user variable itself or, in an analysis, only a copy
	 */
	static LocalVariable userVariable(String name, Variables variables, boolean executeSideEffects) {
		return new LocalVariable(name, variables.getJavaType(name), variables.getValue(name), !variables.isFinal(name), false, executeSideEffects ? variables : null, -1, null, null);
	}

	private LocalVariable(String name, JavaType declaredType, @Nullable Object value, boolean assignable, boolean assignableOnce, @Nullable Variables userVariables, int declarationStart, @Nullable String calledMethod, @Nullable Object constant) {
		this.name = name;
		this.declaredType = declaredType;
		this.value = value;
		this.assignable = assignable;
		this.assignableOnce = assignableOnce;
		this.userVariables = userVariables;
		this.declarationStart = declarationStart;
		this.calledMethod = calledMethod;
		this.constant = constant;
	}

	/**
	 * Whether the script may contain an assignment to this variable
	 */
	boolean isAssignable() {
		return assignable;
	}

	@Nullable
	Object getValue() {
		return userVariables != null ? userVariables.getValue(name) : value;
	}

	/**
	 * @throws IllegalStateException if the variable is final and has been assigned before
	 */
	void setValue(@Nullable Object value) {
		if (assignableOnce && assigned) {
			throw new IllegalStateException("Variable '" + name + "' is final and has already been assigned");
		}
		assigned = true;
		if (userVariables != null) {
			userVariables.setValue(name, value);
		} else {
			this.value = value;
		}
	}
}
