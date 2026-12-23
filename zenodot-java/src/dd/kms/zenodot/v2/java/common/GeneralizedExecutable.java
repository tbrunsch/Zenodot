package dd.kms.zenodot.v2.java.common;

import dd.kms.zenodot.v2.core.common.Nullable;

import java.lang.reflect.Executable;

/**
 * Something that can be called with arguments: a method or constructor of a class, or a method declared in a script,
 * for which no {@link Executable} exists. It plays the same role as {@link GeneralizedField} for fields, but it only
 * describes the executable and cannot call it: a script method can only run as part of its script, and a call from
 * outside would bypass the access listeners and execution limits.
 */
public interface GeneralizedExecutable
{
	/**
	 * Returns the description of a method or constructor of a class. Two descriptions of the same {@code Executable}
	 * are equal.
	 */
	static GeneralizedExecutable of(Executable executable) {
		return dd.kms.zenodot.v2.java.impl.common.JavaExecutable.of(executable);
	}

	/**
	 * Returns the underlying {@code Executable}, or {@code null} if there is none (methods declared in a script). It
	 * is the construct reported to access listeners and the owner of the tags.<br>
	 * <br>
	 * To find out how to call this executable, use the methods of this interface: the parameters and modifiers of the
	 * underlying {@code Executable} may differ from what a call in a script looks like.
	 */
	@Nullable
	Executable getWrappedExecutable();

	/**
	 * Returns the name of a method or the simple name of the class whose instances a constructor creates
	 */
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

	/**
	 * Returns true if the executable is called on an instance, and false for static methods, constructors and methods
	 * declared in a script
	 */
	boolean isInstanceMethod();

	/**
	 * Returns the name and the parameter types, e.g. {@code format(String, Object...)}
	 */
	@Override
	String toString();
}
