package dd.kms.zenodot.v2.java.impl.common;

import dd.kms.zenodot.v2.java.common.GeneralizedExecutable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

/**
 * A method or constructor of a class
 */
public final class JavaExecutable extends AbstractGeneralizedExecutable
{
	public static JavaExecutable of(Executable executable) {
		return new JavaExecutable(executable);
	}

	public static List<GeneralizedExecutable> ofAll(Collection<? extends Executable> executables) {
		return executables.stream().map(JavaExecutable::of).collect(Collectors.toList());
	}

	private final Executable	executable;
	private final Class<?>[]	parameterTypes;

	private JavaExecutable(Executable executable) {
		this.executable = executable;
		this.parameterTypes = executable.getParameterTypes();
	}

	@Override
	public Executable getWrappedExecutable() {
		return executable;
	}

	@Override
	public String getName() {
		return executable instanceof Constructor ? executable.getDeclaringClass().getSimpleName() : executable.getName();
	}

	@Override
	public Class<?>[] getParameterTypes() {
		return parameterTypes.clone();
	}

	@Override
	public boolean isVarArgs() {
		return executable.isVarArgs();
	}

	@Override
	public Class<?> getReturnType() {
		return executable instanceof Method ? ((Method) executable).getReturnType() : executable.getDeclaringClass();
	}

	@Override
	public boolean isInstanceMethod() {
		return executable instanceof Method && !Modifier.isStatic(executable.getModifiers());
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) return true;
		if (o == null || getClass() != o.getClass()) return false;
		return executable.equals(((JavaExecutable) o).executable);
	}

	@Override
	public int hashCode() {
		return executable.hashCode();
	}
}
