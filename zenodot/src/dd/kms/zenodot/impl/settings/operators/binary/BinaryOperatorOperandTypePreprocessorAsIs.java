package dd.kms.zenodot.impl.settings.operators.binary;

import dd.kms.zenodot.api.settings.operators.OperatorException;
import dd.kms.zenodot.api.settings.operators.binary.BinaryOperatorOperandTypePreprocessor;

public class BinaryOperatorOperandTypePreprocessorAsIs implements BinaryOperatorOperandTypePreprocessor
{
	@Override
	public OperandTypes getOperandTypesToApply(Class<?> lhsType, Class<?> rhsType) throws OperatorException {
		return new OperandTypes(lhsType, rhsType);
	}
}
