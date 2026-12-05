package dd.kms.zenodot.api.settings.operators.binary;

import dd.kms.zenodot.api.settings.operators.OperatorException;

import java.util.Objects;
import java.util.function.BiPredicate;

/**
 * Preprocessor of operand types such that we don't have to register operator implementations for all pairs of supported
 * types. For example, it suffices to register an implementation {@code +(int, int)} and the unboxing preprocessor {@link #UNBOXED}
 * to support {@code +(int, Character)}: {@code Character} will first be unboxed to {@code char}, which can then be
 * widened to {@code int} for calling the implementation of {@code +(int, int)}. Without unboxing, {@code Character}
 * could not be converted to {@code int} and one would have had to register an implementation for {@code +(int, Character)}
 * (and various other combinations).
 */
public interface BinaryOperatorOperandTypePreprocessor
{
	BinaryOperatorOperandTypePreprocessor	AS_IS	= new dd.kms.zenodot.impl.settings.operators.binary.BinaryOperatorOperandTypePreprocessorAsIs();
	BinaryOperatorOperandTypePreprocessor	UNBOXED	= new dd.kms.zenodot.impl.settings.operators.binary.BinaryOperatorOperandTypePreprocessorUnboxed();

	default BinaryOperatorOperandTypePreprocessor withCondition(BiPredicate<Class<?>, Class<?>> condition) {
		return new dd.kms.zenodot.impl.settings.operators.binary.BinaryOperatorOperandTypePreprocessorWithCondition(this, condition);
	}

	OperandTypes getOperandTypesToApply(Class<?> lhsType, Class<?> rhsType) throws OperatorException;

	class OperandTypes
	{
		public final Class<?> lhsType;
		public final Class<?> rhsType;

		public OperandTypes(Class<?> lhsType, Class<?> rhsType) {
			this.lhsType = lhsType;
			this.rhsType = rhsType;
		}

		@Override
		public boolean equals(Object o) {
			if (o == null || getClass() != o.getClass()) return false;
			OperandTypes that = (OperandTypes) o;
			return Objects.equals(lhsType, that.lhsType) && Objects.equals(rhsType, that.rhsType);
		}

		@Override
		public int hashCode() {
			return Objects.hash(lhsType, rhsType);
		}
	}
}
