package dd.kms.zenodot.framework.wrappers;

import dd.kms.zenodot.api.common.ReflectionUtils;

import java.lang.reflect.Executable;
import java.util.Collections;
import java.util.List;

/**
 * "Regular" view on executables (methods, constructors). For non-variadic executables,
 * this is the only available view. For variadic methods, this view pretends that the
 * underlying executable is non-variadic, treating the variadic part as a single array.
 * The other view on variadic methods is {@link VariadicExecutableInfo}.
 */
public class RegularExecutableInfo extends ExecutableInfo
{
	public RegularExecutableInfo(Executable executable) {
		super(executable);
	}

	@Override
	boolean doIsArgumentIndexValid(int argIndex) {
		return argIndex < getNumberOfArguments();
	}

	@Override
	List<Class<?>> doGetExpectedArgumentTypes(int argIndex) {
		return Collections.singletonList(getExpectedArgumentType(argIndex));
	}

	private Class<?> getExpectedArgumentType(int argIndex) {
		int lastIndex = getNumberOfArguments() - 1;
		if (argIndex > lastIndex) {
			throw new IndexOutOfBoundsException("Argument index " + argIndex + " is not in the range [0, " + lastIndex + "]");
		}
		return member.getParameterTypes()[argIndex];
	}

	@Override
	Object[] doCreateArgumentArray(List<ObjectInfo> argumentInfos) {
		int numArguments = getNumberOfArguments();
		if (argumentInfos.size() != numArguments) {
			throw new IllegalArgumentException("Expected " + numArguments + " arguments, but number is " + argumentInfos.size());
		}
		Object[] arguments = new Object[numArguments];
		for (int i = 0; i < numArguments; i++) {
			Object argument = argumentInfos.get(i).getObject();
			Class<?> expectedArgumentType = getExpectedArgumentType(i);
			arguments[i] = ReflectionUtils.convertTo(argument, expectedArgumentType, false);
		}
		return arguments;
	}
}
