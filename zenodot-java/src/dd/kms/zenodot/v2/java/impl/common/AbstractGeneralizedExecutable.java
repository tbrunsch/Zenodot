package dd.kms.zenodot.v2.java.impl.common;

import dd.kms.zenodot.v2.java.common.GeneralizedExecutable;

import java.util.ArrayList;
import java.util.List;

public abstract class AbstractGeneralizedExecutable implements GeneralizedExecutable
{
	@Override
	public String toString() {
		Class<?>[] parameterTypes = getParameterTypes();
		List<String> parameterTypeNames = new ArrayList<>(parameterTypes.length);
		for (int i = 0; i < parameterTypes.length; i++) {
			boolean isVariadicParameter = isVarArgs() && i == parameterTypes.length - 1;
			parameterTypeNames.add(isVariadicParameter
				? parameterTypes[i].getComponentType().getSimpleName() + "..."
				: parameterTypes[i].getSimpleName());
		}
		return getName() + "(" + String.join(", ", parameterTypeNames) + ")";
	}
}
