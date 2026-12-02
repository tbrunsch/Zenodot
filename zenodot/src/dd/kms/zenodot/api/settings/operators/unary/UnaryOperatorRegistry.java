package dd.kms.zenodot.api.settings.operators.unary;

import dd.kms.zenodot.api.settings.operators.OperatorException;

import java.util.Collection;
import java.util.function.Function;

public interface UnaryOperatorRegistry
{
	static UnaryOperatorRegistry create() {
		return new dd.kms.zenodot.impl.settings.operators.unary.UnaryOperatorRegistryImpl();
	}

	static UnaryOperatorRegistry defaultRegistry() {
		return create()
			.registerPrefixOperatorsWithAssignment()
			.registerSignOperators()
			.registerNegationOperators();
	}

	<T> UnaryOperatorRegistry register(String operator, Class<T> operandClass, Class<?> resultClass, Function<T, ?> operatorImplementation);
	<T> UnaryOperatorRegistry register(String operator, Class<T> operandClass, Class<?> resultClass, UnaryOperatorMode operatorMode, Function<T, ?> operatorImplementation);

	UnaryOperatorRegistry registerPrefixOperatorsWithAssignment();
	UnaryOperatorRegistry registerSignOperators();
	UnaryOperatorRegistry registerNegationOperators();

	Collection<String> getOperators();
	Collection<UnaryOperatorInfo> getOperatorInfos(String operator);
	UnaryOperatorInfo getBestMatchingOperatorInfo(String operator, Class<?> operandType) throws OperatorException;
}
