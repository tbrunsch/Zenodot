package dd.kms.zenodot.impl.settings.operators.binary;

import dd.kms.zenodot.api.settings.operators.OperatorException;
import dd.kms.zenodot.api.settings.operators.binary.BinaryOperatorOperandTypePreprocessor;
import dd.kms.zenodot.framework.wrappers.InfoProvider;

import java.util.function.BiPredicate;

public class BinaryOperatorOperandTypePreprocessorWithCondition implements BinaryOperatorOperandTypePreprocessor
{
	private final BinaryOperatorOperandTypePreprocessor	operandTypePreprocessor;
	private final BiPredicate<Class<?>, Class<?>>		condition;

	public BinaryOperatorOperandTypePreprocessorWithCondition(BinaryOperatorOperandTypePreprocessor operandTypePreprocessor, BiPredicate<Class<?>, Class<?>> condition) {
		this.operandTypePreprocessor = operandTypePreprocessor;
		this.condition = condition;
	}

	@Override
	public OperandTypes getOperandTypesToApply(Class<?> lhsType, Class<?> rhsType) throws OperatorException {
		if (!condition.test(lhsType, rhsType)) {
			throw new OperatorException("The operator is not applicable to types " + InfoProvider.getTypeDescription(lhsType) + " and " + InfoProvider.getTypeDescription(rhsType));
		}
		return operandTypePreprocessor.getOperandTypesToApply(lhsType, rhsType);
	}
}
