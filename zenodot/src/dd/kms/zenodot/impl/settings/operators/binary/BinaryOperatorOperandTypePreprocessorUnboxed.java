package dd.kms.zenodot.impl.settings.operators.binary;

import dd.kms.zenodot.api.common.ReflectionUtils;
import dd.kms.zenodot.api.settings.operators.OperatorException;
import dd.kms.zenodot.api.settings.operators.binary.BinaryOperatorOperandTypePreprocessor;
import dd.kms.zenodot.framework.wrappers.InfoProvider;

public class BinaryOperatorOperandTypePreprocessorUnboxed implements BinaryOperatorOperandTypePreprocessor
{
	@Override
	public OperandTypes getOperandTypesToApply(Class<?> lhsType, Class<?> rhsType) throws OperatorException {
		Class<?> primitiveLhsType;
		Class<?> primitiveRhsType;
		try {
			primitiveLhsType = ReflectionUtils.getPrimitiveClass(lhsType);
			primitiveRhsType = ReflectionUtils.getPrimitiveClass(rhsType);
		} catch (IllegalArgumentException e) {
			throw new OperatorException("Operator is not applicable to operand types " + InfoProvider.getTypeDescription(lhsType) + " and " + InfoProvider.getTypeDescription(rhsType), e);
		}
		return new OperandTypes(primitiveLhsType, primitiveRhsType);
	}
}
