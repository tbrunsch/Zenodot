package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.api.eval.JavaType;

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

	LocalVariable(String name, JavaType declaredType, @Nullable Object value, boolean isFinal, @Nullable Consumer<Object> writeThrough) {
		this.name = name;
		this.declaredType = declaredType;
		this.value = value;
		this.isFinal = isFinal;
		this.writeThrough = writeThrough;
	}
}
