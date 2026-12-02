package dd.kms.zenodot.api.settings.operators.binary;

import dd.kms.zenodot.api.settings.operators.OperatorException;

import java.util.Collection;

public interface BinaryOperatorRegistry
{
	static BinaryOperatorRegistry create() {
		return new dd.kms.zenodot.impl.settings.operators.binary.BinaryOperatorRegistryImpl();
	}

	static BinaryOperatorRegistry defaultRegistry() {
		return create()
			.registerBinaryOperators12()	// *, /, %
			.registerBinaryOperators11()	// +, -
			.registerBinaryOperators10()	// <<, >>, >>>
			.registerBinaryOperators9()		// <, <=, >, >=
			.registerBinaryOperators8()		// ==, !=
			.registerBinaryOperators7()		// &
			.registerBinaryOperators6()		// ^
			.registerBinaryOperators5()		// |
			.registerBinaryOperators4()		// &&
			.registerBinaryOperators3()		// ||
			.registerBinaryOperators1();	// =, +=, -=, *=, /=, %=, &=, ^=, |=, <<=, >>=, >>>=
	}

	void register(BinaryOperatorInfo operatorInfo);

	/** Registers *, /, % */
	BinaryOperatorRegistry registerBinaryOperators12();

	/** Registers +, - */
	BinaryOperatorRegistry registerBinaryOperators11();

	/** Registers <<, >>, >>> */
	BinaryOperatorRegistry registerBinaryOperators10();

	/** Registers <, <=, >, >= */
	BinaryOperatorRegistry registerBinaryOperators9();

	/** Registers ==, != */
	BinaryOperatorRegistry registerBinaryOperators8();

	/** Registers & */
	BinaryOperatorRegistry registerBinaryOperators7();

	/** Registers ^ */
	BinaryOperatorRegistry registerBinaryOperators6();

	/** Registers | */
	BinaryOperatorRegistry registerBinaryOperators5();

	/** Registers && */
	BinaryOperatorRegistry registerBinaryOperators4();

	/** Registers || */
	BinaryOperatorRegistry registerBinaryOperators3();

	/** Registers =, +=, -=, *=, /=, %=, &=, ^=, |=, <<=, >>=, >>>= */
	BinaryOperatorRegistry registerBinaryOperators1();

	Collection<String> getOperators();
	Collection<BinaryOperatorInfo> getOperatorInfos(String operator);
	Associativity getAssociativity(String operator);
	int getPrecedence(String operator);
	int getMinimumPrecedence();
	Collection<BinaryOperatorInfo> getMatchingOperatorInfos(String operator, Class<?> lhsOperandType);
	BinaryOperatorInfo getBestMatchingOperatorInfo(String operator, Class<?> lhsOperandType, Class<?> rhsOperandType) throws OperatorException;
}
