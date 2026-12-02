package dd.kms.zenodot.framework.wrappers;

import dd.kms.zenodot.api.common.ReflectionUtils;

import java.lang.reflect.Array;
import java.lang.reflect.Executable;
import java.util.ArrayList;
import java.util.List;

/**
 * "Variadic" view on variadic executables (methods, constructors). This view only
 * considers the variadic nature of a variadic executable and does not accept arrays
 * instead of the variadic part. Arrays are accepted by the "regular" view
 * {@link RegularExecutableInfo} of variadic executables.<br>
 * <br>
 * It turned out that dealing with views on executables avoids cumbersome case distinctions
 * for variadic methods: Instead of assuming that there is one (variadic) executable available,
 * we pretend that there are two available: a regular executable and a purely variadic executable.
 * Since overloaded methods had to be handled anyway, no extra code had to be written.
 */
public class VariadicExecutableInfo extends ExecutableInfo
{
	public VariadicExecutableInfo(Executable executable) {
		super(executable);

		assert isVariadic() : "Cannot create VariadicExecutableInfo for non-variadic methods";
	}

	@Override
	boolean doIsArgumentIndexValid(int argIndex) {
		return true;
	}

	@Override
	List<Class<?>> doGetExpectedArgumentTypes(int argIndex) {
		int lastIndex = getNumberOfArguments() - 1;
		List<Class<?>> argumentTypes = new ArrayList<Class<?>>(2);
		if (argIndex <= lastIndex) {
			argumentTypes.add(member.getParameterTypes()[argIndex]);
		}
		if (argIndex >= lastIndex) {
			argumentTypes.add(member.getParameterTypes()[lastIndex].getComponentType());
		}
		return argumentTypes;
	}

	@Override
	Object[] doCreateArgumentArray(List<ObjectInfo> argumentInfos) {
		int numArguments = getNumberOfArguments();
		int realNumArguments = argumentInfos.size();
		if (realNumArguments < numArguments - 1) {
			throw new IllegalArgumentException("Expected " + numArguments + " arguments, but number is " + realNumArguments);
		}

		Object[] arguments = new Object[numArguments];
		int variadicArgumentIndex = numArguments - 1;
		for (int i = 0; i < variadicArgumentIndex; i++) {
			Object argument = argumentInfos.get(i).getObject();
			arguments[i] = ReflectionUtils.convertTo(argument, member.getParameterTypes()[i], false);
		}

		// variadic arguments exist
		Class<?> varArgClass = member.getParameterTypes()[variadicArgumentIndex];
		if (realNumArguments == numArguments) {
			// special case: 1 variadic parameter, which could either be of the declared parameter type (preferred) or its component type
			Object variadicArgument = argumentInfos.get(variadicArgumentIndex).getObject();
			if (varArgClass.isInstance(variadicArgument)) {
				arguments[variadicArgumentIndex] = ReflectionUtils.convertTo(variadicArgument, varArgClass, false);
				return arguments;
			}
			// it must be an instance of the component type -> fallthrough to the general handling of variadic parameters
		}

		int numVarArgs = realNumArguments - numArguments + 1;
		Class<?> varArgComponentClass = varArgClass.getComponentType();
		Object varArgArray = Array.newInstance(varArgComponentClass, numVarArgs);
		for (int i = 0; i < numVarArgs; i++) {
			Object argument = argumentInfos.get(variadicArgumentIndex + i).getObject();
			Array.set(varArgArray, i, ReflectionUtils.convertTo(argument, varArgComponentClass, false));
		}
		arguments[variadicArgumentIndex] = varArgArray;
		return arguments;
	}
}
