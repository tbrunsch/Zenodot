package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.api.eval.JavaType;
import dd.kms.zenodot.v2.java.api.eval.JavaTypes;

import java.util.function.Consumer;

/**
 * A variable of a run: a local variable of the script, a lambda parameter or a copy of a user variable
 */
final class LocalVariable
{
	final String				name;
	final JavaType				declaredType;
	final boolean				isFinal;
	@Nullable
	Object						value;
	/**
	 * For user variables: writes assigned values back in execution runs
	 */
	@Nullable
	final Consumer<Object>		writeThrough;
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

	static LocalVariable undeclared(String name, String calledMethod) {
		return new LocalVariable(name, JavaTypes.NULL_TYPE, null, true, null, -1, calledMethod);
	}

	LocalVariable(String name, JavaType declaredType, @Nullable Object value, boolean isFinal, @Nullable Consumer<Object> writeThrough, int declarationStart) {
		this(name, declaredType, value, isFinal, writeThrough, declarationStart, null);
	}

	private LocalVariable(String name, JavaType declaredType, @Nullable Object value, boolean isFinal, @Nullable Consumer<Object> writeThrough, int declarationStart, @Nullable String calledMethod) {
		this.name = name;
		this.declaredType = declaredType;
		this.value = value;
		this.isFinal = isFinal;
		this.writeThrough = writeThrough;
		this.declarationStart = declarationStart;
		this.calledMethod = calledMethod;
	}
}
