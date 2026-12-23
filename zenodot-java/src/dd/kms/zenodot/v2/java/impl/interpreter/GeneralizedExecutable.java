package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.lang.reflect.Executable;

/**
 * Something that can be called with arguments: a method or constructor of a class, or a method declared in a script,
 * for which no {@link Executable} exists. It plays the same role as
 * {@link dd.kms.zenodot.v2.java.common.GeneralizedField} for fields. The evaluation of arguments and the overload
 * resolution only use this interface.
 */
interface GeneralizedExecutable
{
	/**
	 * Returns the underlying {@code Executable}, or {@code null} if there is none (methods declared in a script). It
	 * is the construct reported to access listeners and the owner of the tags.
	 */
	@Nullable
	Executable getWrappedExecutable();

	String getName();

	/**
	 * Returns the types of the parameters. If {@link #isVarArgs()} is true, then the last one is an array type.
	 */
	Class<?>[] getParameterTypes();

	boolean isVarArgs();

	/**
	 * Returns the return type of a method or the class whose instances a constructor creates
	 */
	Class<?> getReturnType();
}
