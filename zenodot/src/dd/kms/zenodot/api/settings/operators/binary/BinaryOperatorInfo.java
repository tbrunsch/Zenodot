package dd.kms.zenodot.api.settings.operators.binary;

import dd.kms.zenodot.api.common.Nullable;
import dd.kms.zenodot.api.common.NullableOptional;

import java.util.function.BiFunction;
import java.util.function.Function;

public class BinaryOperatorInfo
{
	private final String									operator;
	private final int										precedence;
	private final Associativity								associativity;
	private final Class<?>									lhsOperandType;
	private final Class<?>									rhsOperandType;
	private final BinaryOperatorOperandTypePreprocessor		operandTypePreprocessor;
	private final BiFunction<Class<?>, Class<?>, Class<?>>	resultTypeProvider;
	private final BinaryOperatorMode						operatorMode;
	private final BiFunction<Object, Object, Object>		implementation;

	/**
	 * If {@code null}, then short circuit evaluation is not possible.
	 */
	@Nullable
	private final Function<Object, NullableOptional<?>>		shortCircuitImplementation;

	/**
	 * Use the {@link BinaryOperatorInfoBuilder} to create instances of this class.
	 */
	BinaryOperatorInfo(String operator, int precedence, Associativity associativity, Class<?> lhsOperandType, Class<?> rhsOperandType, BinaryOperatorOperandTypePreprocessor operandTypePreprocessor, BiFunction<Class<?>, Class<?>, Class<?>> resultTypeProvider, BinaryOperatorMode operatorMode, BiFunction<Object, Object, Object> implementation, @Nullable Function<Object, NullableOptional<?>> shortCircuitImplementation) {
		if (shortCircuitImplementation != null && operatorMode == BinaryOperatorMode.RETURN_RIGHT_OPERAND_ASSIGN_RESULT_RIGHT) {
			throw new IllegalArgumentException("Binary operators that support short circuit evaluation must not return the right operand");
		}
		this.operator = operator;
		this.precedence = precedence;
		this.associativity = associativity;
		this.lhsOperandType = lhsOperandType;
		this.rhsOperandType = rhsOperandType;
		this.operandTypePreprocessor = operandTypePreprocessor;
		this.resultTypeProvider = resultTypeProvider;
		this.operatorMode = operatorMode;
		this.implementation = implementation;
		this.shortCircuitImplementation = shortCircuitImplementation;
	}

	public String getOperator() {
		return operator;
	}

	public int getPrecedence() {
		return precedence;
	}

	public Associativity getAssociativity() {
		return associativity;
	}

	public Class<?> getLhsOperandType() {
		return lhsOperandType;
	}

	public Class<?> getRhsOperandType() {
		return rhsOperandType;
	}

	public BinaryOperatorOperandTypePreprocessor getOperandTypePreprocessor() {
		return operandTypePreprocessor;
	}

	public BiFunction<Class<?>, Class<?>, Class<?>> getResultTypeProvider() {
		return resultTypeProvider;
	}

	public BinaryOperatorMode getOperatorMode() {
		return operatorMode;
	}

	public BiFunction<Object, Object, Object> getImplementation() {
		return implementation;
	}

	@Nullable
	public Function<Object, NullableOptional<?>> getShortCircuitImplementation() {
		return shortCircuitImplementation;
	}

	@Override
	public String toString() {
		return lhsOperandType.getSimpleName() + " " + operator + " " + rhsOperandType.getSimpleName();
	}
}
