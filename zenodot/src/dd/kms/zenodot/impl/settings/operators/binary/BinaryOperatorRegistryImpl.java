package dd.kms.zenodot.impl.settings.operators.binary;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import dd.kms.zenodot.api.common.NullableOptional;
import dd.kms.zenodot.api.common.ReflectionUtils;
import dd.kms.zenodot.api.settings.operators.OperatorException;
import dd.kms.zenodot.api.settings.operators.binary.*;
import dd.kms.zenodot.framework.wrappers.InfoProvider;
import dd.kms.zenodot.impl.overloadresolution.OverloadResolver;

import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.stream.Collectors;

public class BinaryOperatorRegistryImpl implements BinaryOperatorRegistry
{
	private final Multimap<String, BinaryOperatorInfo>	operatorInfos;
	private int minimumPrecedence;

	public BinaryOperatorRegistryImpl() {
		operatorInfos = ArrayListMultimap.create();
		minimumPrecedence = Integer.MAX_VALUE;
	}

	public BinaryOperatorRegistryImpl(BinaryOperatorRegistry that) {
		operatorInfos = ArrayListMultimap.create();
		Collection<String> operators = that.getOperators();
		for (String operator : operators) {
			Collection<BinaryOperatorInfo> specificOperatorInfos = that.getOperatorInfos(operator);
			for (BinaryOperatorInfo specificOperatorInfo : specificOperatorInfos) {
				operatorInfos.put(operator, specificOperatorInfo);
			}
		}
		minimumPrecedence = that.getMinimumPrecedence();
	}

	@Override
	public Collection<String> getOperators() {
		return operatorInfos.keySet();
	}

	@Override
	public Collection<BinaryOperatorInfo> getOperatorInfos(String operator) {
		return operatorInfos.get(operator);
	}

	@Override
	public Associativity getAssociativity(String operator) {
		Collection<BinaryOperatorInfo> operatorInfos = getOperatorInfos(operator);
		Iterator<BinaryOperatorInfo> iter = operatorInfos.iterator();
		if (iter.hasNext()) {
			BinaryOperatorInfo firstOperatorInfo = iter.next();
			// We only have to look at the first operator info. register(BinaryOperatorInfo) ensures that all have the same associativity.
			return firstOperatorInfo.getAssociativity();
		}
		throw new IllegalArgumentException("Unknown operator: " + operator);
	}

	@Override
	public int getPrecedence(String operator) {
		Collection<BinaryOperatorInfo> operatorInfos = getOperatorInfos(operator);
		Iterator<BinaryOperatorInfo> iter = operatorInfos.iterator();
		if (iter.hasNext()) {
			BinaryOperatorInfo firstOperatorInfo = iter.next();
			// We only have to look at the first operator info. register(BinaryOperatorInfo) ensures that all have the same precedence.
			return firstOperatorInfo.getPrecedence();
		}
		throw new IllegalArgumentException("Unknown operator: " + operator);
	}

	@Override
	public int getMinimumPrecedence() {
		return minimumPrecedence;
	}

	@Override
	public Collection<BinaryOperatorInfo> getMatchingOperatorInfos(String operator, Class<?> lhsOperandType) {
		OverloadResolver<BinaryOperatorInfo> overloadResolver = new OverloadResolver<>(lhsOperandType);
		Collection<BinaryOperatorInfo> operatorInfos = getOperatorInfos(operator);
		for (BinaryOperatorInfo operatorInfo : operatorInfos) {
			overloadResolver.registerRegularOverload(operatorInfo, operatorInfo.getLhsOperandType());
		}
		return overloadResolver.getMatchingOverloads();
	}

	@Override
	public BinaryOperatorInfo getBestMatchingOperatorInfo(String operator, Class<?> lhsOperandType, Class<?> rhsOperandType) throws OperatorException {
		OverloadResolver<BinaryOperatorInfo> overloadResolver = new OverloadResolver<>(lhsOperandType, rhsOperandType);
		Collection<BinaryOperatorInfo> operatorInfos = getOperatorInfos(operator);
		for (BinaryOperatorInfo operatorInfo : operatorInfos) {
			overloadResolver.registerRegularOverload(operatorInfo, operatorInfo.getLhsOperandType(), operatorInfo.getRhsOperandType());
		}
		List<BinaryOperatorInfo> bestMatchingOperatorInfos = overloadResolver.getBestMatchingOverloads().stream()
			.filter(info -> info.isApplicableToOperandTypes(lhsOperandType, rhsOperandType))
			.collect(Collectors.toList());
		int size = bestMatchingOperatorInfos.size();
		if (size == 0) {
			String leftTarget = createOperandDescription(lhsOperandType);
			String rightTarget = createOperandDescription(rhsOperandType);
			throw new OperatorException("Binary operator '" + operator + "' cannot be applied to " + leftTarget + " and " + rightTarget);
		} else if (size > 1) {
			Class<?> lhsOperandType1 = bestMatchingOperatorInfos.get(0).getLhsOperandType();
			Class<?> rhsOperandType1 = bestMatchingOperatorInfos.get(0).getRhsOperandType();
			Class<?> lhsOperandType2 = bestMatchingOperatorInfos.get(1).getLhsOperandType();
			Class<?> rhsOperandType2 = bestMatchingOperatorInfos.get(1).getRhsOperandType();
			throw new OperatorException("Binary operator '" + operator + "' is ambiguous for types '" + lhsOperandType.getSimpleName() + "' and '" + rhsOperandType.getSimpleName() + "': Implementations are available for ('" + lhsOperandType1.getSimpleName() + "', '" + rhsOperandType1.getSimpleName() + "') and ('" + lhsOperandType2.getSimpleName() + "', '" + rhsOperandType2.getSimpleName() + "')");
		} else {
			return bestMatchingOperatorInfos.get(0);
		}
	}

	private String createOperandDescription(Class<?> operandType) {
		return operandType == InfoProvider.NO_TYPE ? "null" : "instances of type '" + operandType.getSimpleName() + "'";
	}

	@Override
	public void register(BinaryOperatorInfo operatorInfo) {
		String operator = operatorInfo.getOperator();
		Associativity operatorAssociativity = operatorInfo.getAssociativity();
		int operatorPrecedence = operatorInfo.getPrecedence();
		if (operatorInfos.containsKey(operator)) {
			Associativity associativity = getAssociativity(operator);
			if (operatorAssociativity != associativity) {
				throw new IllegalArgumentException("An implementation has already been registered for the operator \"" + operator + "\" with deviating associativity: " + associativity + " (registered) vs. " + operatorAssociativity + " (new)");
			}
			int precedence = getPrecedence(operator);
			if (operatorPrecedence != precedence) {
				throw new IllegalArgumentException("An implementation has already been registered for the operator \"" + operator + "\" with deviating precedence: " + precedence + " (registered) vs. " + operatorPrecedence + " (new)");
			}
		}
		operatorInfos.put(operator, operatorInfo);
		minimumPrecedence = Math.min(minimumPrecedence, operatorPrecedence);
	}

	@Override
	public BinaryOperatorRegistry registerBinaryOperators12() {
		registerNumericOperator("*", 12, Associativity.LEFT_TO_RIGHT, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b);
		registerNumericOperator("/", 12, Associativity.LEFT_TO_RIGHT, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b);
		registerNumericOperator("%", 12, Associativity.LEFT_TO_RIGHT, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b);
		return this;
	}

	@Override
	public BinaryOperatorRegistry registerBinaryOperators11() {
		registerNumericOperator("+", 11, Associativity.LEFT_TO_RIGHT, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b);
		registerNumericOperator("-", 11, Associativity.LEFT_TO_RIGHT, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b);

		// String concatenation
		registerOperator("+", 11, Associativity.LEFT_TO_RIGHT, String.class, String.class, String.class, BinaryOperatorMode.RETURN_RESULT, (s1, s2) -> s1 + s2, (lhsClass, rhsClass) -> lhsClass != null || rhsClass != null);
		registerOperator("+", 11, Associativity.LEFT_TO_RIGHT, String.class, Object.class, String.class, BinaryOperatorMode.RETURN_RESULT, (s1, s2) -> s1 + s2, (lhsClass, rhsClass) -> lhsClass != null);
		registerOperator("+", 11, Associativity.LEFT_TO_RIGHT, Object.class, String.class, String.class, BinaryOperatorMode.RETURN_RESULT, (s1, s2) -> s1 + s2, (lhsClass, rhsClass) -> rhsClass != null);

		return this;
	}

	@Override
	public BinaryOperatorRegistry registerBinaryOperators10() {
		registerShiftOperator("<<", 10, Associativity.LEFT_TO_RIGHT, (a, b) -> a << b,	(a, b) -> a << b,	(a, b) -> a << b,	(a, b) -> a << b,	(a, b) -> a << b);
		registerShiftOperator(">>", 10, Associativity.LEFT_TO_RIGHT, (a, b) -> a >> b,	(a, b) -> a >> b,	(a, b) -> a >> b,	(a, b) -> a >> b,	(a, b) -> a >> b);
		registerShiftOperator(">>>", 10, Associativity.LEFT_TO_RIGHT, (a, b) -> a >>> b,	(a, b) -> a >>> b,	(a, b) -> a >>> b,	(a, b) -> a >>> b,	(a, b) -> a >>> b);
		return this;
	}

	@Override
	public BinaryOperatorRegistry registerBinaryOperators9() {
		registerComparisonOperator("<", 9, Associativity.LEFT_TO_RIGHT, (a, b) -> a < b,	(a, b) -> a < b,	(a, b) -> a < b,	(a, b) -> a < b,	(a, b) -> a < b,	(a, b) -> a < b,	(a, b) -> a < b);
		registerComparisonOperator("<=", 9, Associativity.LEFT_TO_RIGHT, (a, b) -> a <= b,	(a, b) -> a <= b,	(a, b) -> a <= b,	(a, b) -> a <= b,	(a, b) -> a <= b,	(a, b) -> a <= b,	(a, b) -> a <= b);
		registerComparisonOperator(">", 9, Associativity.LEFT_TO_RIGHT, (a, b) -> a > b,	(a, b) -> a > b,	(a, b) -> a > b,	(a, b) -> a > b,	(a, b) -> a > b,	(a, b) -> a > b,	(a, b) -> a > b);
		registerComparisonOperator(">=", 9, Associativity.LEFT_TO_RIGHT, (a, b) -> a >= b,	(a, b) -> a >= b,	(a, b) -> a >= b,	(a, b) -> a >= b,	(a, b) -> a >= b,	(a, b) -> a >= b,	(a, b) -> a >= b);
		return this;
	}

	@Override
	public BinaryOperatorRegistry registerBinaryOperators8() {
		registerEqualityComparisonOperator("==", 8, Associativity.LEFT_TO_RIGHT, (a, b) -> a.booleanValue() == b.booleanValue(), (a, b) -> a.charValue() == b.charValue(), (a, b) -> a.byteValue() == b.byteValue(), (a, b) -> a.shortValue() == b.shortValue(), (a, b) -> a.intValue() == b.intValue(), (a, b) -> a.longValue() == b.longValue(), (a, b) -> a.floatValue() == b.floatValue(), (a, b) -> a.doubleValue() == b.doubleValue(), (a, b) -> a == b);
		registerEqualityComparisonOperator("!=", 8, Associativity.LEFT_TO_RIGHT, (a, b) -> a.booleanValue() != b.booleanValue(), (a, b) -> a.charValue() != b.charValue(), (a, b) -> a.byteValue() != b.byteValue(), (a, b) -> a.shortValue() != b.shortValue(), (a, b) -> a.intValue() != b.intValue(), (a, b) -> a.longValue() != b.longValue(), (a, b) -> a.floatValue() != b.floatValue(), (a, b) -> a.doubleValue() != b.doubleValue(), (a, b) -> a != b);
		return this;
	}

	@Override
	public BinaryOperatorRegistry registerBinaryOperators7() {
		registerBitOperator("&", 7, Associativity.LEFT_TO_RIGHT, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b);
		return this;
	}

	@Override
	public BinaryOperatorRegistry registerBinaryOperators6() {
		registerBitOperator("^", 6, Associativity.LEFT_TO_RIGHT, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b);
		return this;
	}

	@Override
	public BinaryOperatorRegistry registerBinaryOperators5() {
		registerBitOperator("|", 5, Associativity.LEFT_TO_RIGHT, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b);
		return this;
	}

	@Override
	public BinaryOperatorRegistry registerBinaryOperators4() {
		registerOperator("&&", 4, Associativity.LEFT_TO_RIGHT, boolean.class, boolean.class, boolean.class, BinaryOperatorMode.RETURN_RESULT, (a, b) -> a && b, a -> a ? NullableOptional.empty() : NullableOptional.of(false));
		return this;
	}

	@Override
	public BinaryOperatorRegistry registerBinaryOperators3() {
		registerOperator("||", 3, Associativity.LEFT_TO_RIGHT, boolean.class, boolean.class, boolean.class, BinaryOperatorMode.RETURN_RESULT, (a, b) -> a || b, a -> a ? NullableOptional.of(true) : NullableOptional.empty());
		return this;
	}

	@Override
	public BinaryOperatorRegistry registerBinaryOperators1() {
		registerAssignmentOperator();
		registerNumericOperatorsWithAssignment();
		registerStringConcatenationOperatorWithAssignment();
		registerBitOperatorsWithAssignment();
		registerShiftOperatorsWithAssignment();
		return this;
	}

	private void registerAssignmentOperator() {
		registerOperator("=", 1, Associativity.RIGHT_TO_LEFT, Object.class, Object.class, (lhsType, rhsType) -> rhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> b, (lhsType, rhsType) -> !ReflectionUtils.isPrimitive(lhsType));

		registerOperator("=", 1, Associativity.RIGHT_TO_LEFT, boolean.class, boolean.class, (lhsType, rhsType) -> rhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> b, (lhsType, rhsType) -> ReflectionUtils.isPrimitive(lhsType));
		registerOperator("=", 1, Associativity.RIGHT_TO_LEFT, char.class, char.class, (lhsType, rhsType) -> rhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> b, (lhsType, rhsType) -> ReflectionUtils.isPrimitive(lhsType));
		registerOperator("=", 1, Associativity.RIGHT_TO_LEFT, byte.class, byte.class, (lhsType, rhsType) -> rhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> b, (lhsType, rhsType) -> ReflectionUtils.isPrimitive(lhsType));
		registerOperator("=", 1, Associativity.RIGHT_TO_LEFT, short.class, short.class, (lhsType, rhsType) -> rhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> b, (lhsType, rhsType) -> ReflectionUtils.isPrimitive(lhsType));
		registerOperator("=", 1, Associativity.RIGHT_TO_LEFT, int.class, int.class, (lhsType, rhsType) -> rhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> b, (lhsType, rhsType) -> ReflectionUtils.isPrimitive(lhsType));
		registerOperator("=", 1, Associativity.RIGHT_TO_LEFT, long.class, long.class, (lhsType, rhsType) -> rhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> b, (lhsType, rhsType) -> ReflectionUtils.isPrimitive(lhsType));
		registerOperator("=", 1, Associativity.RIGHT_TO_LEFT, float.class, float.class, (lhsType, rhsType) -> rhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> b, (lhsType, rhsType) -> ReflectionUtils.isPrimitive(lhsType));
		registerOperator("=", 1, Associativity.RIGHT_TO_LEFT, double.class, double.class, (lhsType, rhsType) -> rhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> b, (lhsType, rhsType) -> ReflectionUtils.isPrimitive(lhsType));
	}

	private void registerNumericOperatorsWithAssignment() {
		BiPredicate<Class<?>, Class<?>> applicabilityPredicate = (lhsType, rhsType) -> {
			if (lhsType.isPrimitive()) {
				return true;
			}
			Class<?> primitiveLhsType = ReflectionUtils.getPrimitiveClass(lhsType);
			return ReflectionUtils.isPrimitiveConvertibleTo(int.class, primitiveLhsType, false) && ReflectionUtils.isPrimitiveConvertibleTo(rhsType, primitiveLhsType, false);
		};
		registerOperatorWithAssignment("+=", 1, Associativity.RIGHT_TO_LEFT, char.class, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, applicabilityPredicate);
		registerOperatorWithAssignment("+=", 1, Associativity.RIGHT_TO_LEFT, byte.class, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, applicabilityPredicate);
		registerOperatorWithAssignment("+=", 1, Associativity.RIGHT_TO_LEFT, short.class, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, applicabilityPredicate);
		registerOperatorWithAssignment("+=", 1, Associativity.RIGHT_TO_LEFT, int.class, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, applicabilityPredicate);
		registerOperatorWithAssignment("+=", 1, Associativity.RIGHT_TO_LEFT, long.class, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, applicabilityPredicate);
		registerOperatorWithAssignment("+=", 1, Associativity.RIGHT_TO_LEFT, float.class, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, applicabilityPredicate);
		registerOperatorWithAssignment("+=", 1, Associativity.RIGHT_TO_LEFT, double.class, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, applicabilityPredicate);

		registerOperatorWithAssignment("-=", 1, Associativity.RIGHT_TO_LEFT, char.class, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, applicabilityPredicate);
		registerOperatorWithAssignment("-=", 1, Associativity.RIGHT_TO_LEFT, byte.class, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, applicabilityPredicate);
		registerOperatorWithAssignment("-=", 1, Associativity.RIGHT_TO_LEFT, short.class, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, applicabilityPredicate);
		registerOperatorWithAssignment("-=", 1, Associativity.RIGHT_TO_LEFT, int.class, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, applicabilityPredicate);
		registerOperatorWithAssignment("-=", 1, Associativity.RIGHT_TO_LEFT, long.class, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, applicabilityPredicate);
		registerOperatorWithAssignment("-=", 1, Associativity.RIGHT_TO_LEFT, float.class, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, applicabilityPredicate);
		registerOperatorWithAssignment("-=", 1, Associativity.RIGHT_TO_LEFT, double.class, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, applicabilityPredicate);

		registerOperatorWithAssignment("*=", 1, Associativity.RIGHT_TO_LEFT, char.class, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, applicabilityPredicate);
		registerOperatorWithAssignment("*=", 1, Associativity.RIGHT_TO_LEFT, byte.class, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, applicabilityPredicate);
		registerOperatorWithAssignment("*=", 1, Associativity.RIGHT_TO_LEFT, short.class, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, applicabilityPredicate);
		registerOperatorWithAssignment("*=", 1, Associativity.RIGHT_TO_LEFT, int.class, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, applicabilityPredicate);
		registerOperatorWithAssignment("*=", 1, Associativity.RIGHT_TO_LEFT, long.class, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, applicabilityPredicate);
		registerOperatorWithAssignment("*=", 1, Associativity.RIGHT_TO_LEFT, float.class, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, applicabilityPredicate);
		registerOperatorWithAssignment("*=", 1, Associativity.RIGHT_TO_LEFT, double.class, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, applicabilityPredicate);

		registerOperatorWithAssignment("/=", 1, Associativity.RIGHT_TO_LEFT, char.class, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, applicabilityPredicate);
		registerOperatorWithAssignment("/=", 1, Associativity.RIGHT_TO_LEFT, byte.class, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, applicabilityPredicate);
		registerOperatorWithAssignment("/=", 1, Associativity.RIGHT_TO_LEFT, short.class, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, applicabilityPredicate);
		registerOperatorWithAssignment("/=", 1, Associativity.RIGHT_TO_LEFT, int.class, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, applicabilityPredicate);
		registerOperatorWithAssignment("/=", 1, Associativity.RIGHT_TO_LEFT, long.class, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, applicabilityPredicate);
		registerOperatorWithAssignment("/=", 1, Associativity.RIGHT_TO_LEFT, float.class, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, applicabilityPredicate);
		registerOperatorWithAssignment("/=", 1, Associativity.RIGHT_TO_LEFT, double.class, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, applicabilityPredicate);

		registerOperatorWithAssignment("%=", 1, Associativity.RIGHT_TO_LEFT, char.class, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, applicabilityPredicate);
		registerOperatorWithAssignment("%=", 1, Associativity.RIGHT_TO_LEFT, byte.class, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, applicabilityPredicate);
		registerOperatorWithAssignment("%=", 1, Associativity.RIGHT_TO_LEFT, short.class, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, applicabilityPredicate);
		registerOperatorWithAssignment("%=", 1, Associativity.RIGHT_TO_LEFT, int.class, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, applicabilityPredicate);
		registerOperatorWithAssignment("%=", 1, Associativity.RIGHT_TO_LEFT, long.class, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, applicabilityPredicate);
		registerOperatorWithAssignment("%=", 1, Associativity.RIGHT_TO_LEFT, float.class, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, applicabilityPredicate);
		registerOperatorWithAssignment("%=", 1, Associativity.RIGHT_TO_LEFT, double.class, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, applicabilityPredicate);
	}

	private void registerStringConcatenationOperatorWithAssignment() {
		registerOperator("+=", 1, Associativity.RIGHT_TO_LEFT, String.class, Object.class, String.class, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> a + b, (lhsClass, rhsClass) -> lhsClass != null);
	}

	private void registerBitOperatorsWithAssignment() {
		BiPredicate<Class<?>, Class<?>> applicabilityPredicate = (lhsType, rhsType) -> {
			if (lhsType.isPrimitive()) {
				return true;
			}
			Class<?> primitiveLhsType = ReflectionUtils.getPrimitiveClass(lhsType);
			return ReflectionUtils.isPrimitiveConvertibleTo(int.class, primitiveLhsType, false) && ReflectionUtils.isPrimitiveConvertibleTo(rhsType, primitiveLhsType, false);
		};
		registerOperator("&=", 1, Associativity.RIGHT_TO_LEFT, boolean.class, boolean.class, boolean.class, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> a & b);
		registerOperatorWithAssignment("&=", 1, Associativity.RIGHT_TO_LEFT, char.class,		(a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, applicabilityPredicate);
		registerOperatorWithAssignment("&=", 1, Associativity.RIGHT_TO_LEFT, byte.class,		(a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, applicabilityPredicate);
		registerOperatorWithAssignment("&=", 1, Associativity.RIGHT_TO_LEFT, short.class,		(a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, applicabilityPredicate);
		registerOperatorWithAssignment("&=", 1, Associativity.RIGHT_TO_LEFT, int.class,		(a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, applicabilityPredicate);
		registerOperatorWithAssignment("&=", 1, Associativity.RIGHT_TO_LEFT, long.class,		(a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, applicabilityPredicate);

		registerOperator("^=", 1, Associativity.RIGHT_TO_LEFT, boolean.class, boolean.class, boolean.class, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> a ^ b);
		registerOperatorWithAssignment("^=", 1, Associativity.RIGHT_TO_LEFT, char.class,		(a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, applicabilityPredicate);
		registerOperatorWithAssignment("^=", 1, Associativity.RIGHT_TO_LEFT, byte.class,		(a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, applicabilityPredicate);
		registerOperatorWithAssignment("^=", 1, Associativity.RIGHT_TO_LEFT, short.class,		(a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, applicabilityPredicate);
		registerOperatorWithAssignment("^=", 1, Associativity.RIGHT_TO_LEFT, int.class,		(a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, applicabilityPredicate);
		registerOperatorWithAssignment("^=", 1, Associativity.RIGHT_TO_LEFT, long.class,		(a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, applicabilityPredicate);

		registerOperator("|=", 1, Associativity.RIGHT_TO_LEFT, boolean.class, boolean.class, boolean.class, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> a | b);
		registerOperatorWithAssignment("|=", 1, Associativity.RIGHT_TO_LEFT, char.class,		(a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, applicabilityPredicate);
		registerOperatorWithAssignment("|=", 1, Associativity.RIGHT_TO_LEFT, byte.class,		(a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, applicabilityPredicate);
		registerOperatorWithAssignment("|=", 1, Associativity.RIGHT_TO_LEFT, short.class,		(a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, applicabilityPredicate);
		registerOperatorWithAssignment("|=", 1, Associativity.RIGHT_TO_LEFT, int.class,		(a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, applicabilityPredicate);
		registerOperatorWithAssignment("|=", 1, Associativity.RIGHT_TO_LEFT, long.class,		(a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, applicabilityPredicate);
	}

	private void registerShiftOperatorsWithAssignment() {
		BiPredicate<Class<?>, Class<?>> applicabilityPredicate = (lhsType, rhsType) -> {
			if (lhsType.isPrimitive()) {
				return true;
			}
			Class<?> primitiveLhsType = ReflectionUtils.getPrimitiveClass(lhsType);
			return ReflectionUtils.isPrimitiveConvertibleTo(int.class, primitiveLhsType, false);
		};
		registerOperatorWithAssignment("<<=", 1, Associativity.RIGHT_TO_LEFT, char.class,		(a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, applicabilityPredicate);
		registerOperatorWithAssignment("<<=", 1, Associativity.RIGHT_TO_LEFT, byte.class,		(a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, applicabilityPredicate);
		registerOperatorWithAssignment("<<=", 1, Associativity.RIGHT_TO_LEFT, short.class,	(a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, applicabilityPredicate);
		registerOperatorWithAssignment("<<=", 1, Associativity.RIGHT_TO_LEFT, int.class,		(a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, applicabilityPredicate);
		registerOperatorWithAssignment("<<=", 1, Associativity.RIGHT_TO_LEFT, long.class,		(a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, applicabilityPredicate);

		registerOperatorWithAssignment(">>=", 1, Associativity.RIGHT_TO_LEFT, char.class,		(a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, applicabilityPredicate);
		registerOperatorWithAssignment(">>=", 1, Associativity.RIGHT_TO_LEFT, byte.class,		(a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, applicabilityPredicate);
		registerOperatorWithAssignment(">>=", 1, Associativity.RIGHT_TO_LEFT, short.class,	(a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, applicabilityPredicate);
		registerOperatorWithAssignment(">>=", 1, Associativity.RIGHT_TO_LEFT, int.class,		(a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, applicabilityPredicate);
		registerOperatorWithAssignment(">>=", 1, Associativity.RIGHT_TO_LEFT, long.class,		(a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, applicabilityPredicate);

		registerOperatorWithAssignment(">>>=", 1, Associativity.RIGHT_TO_LEFT, char.class,	(a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, applicabilityPredicate);
		registerOperatorWithAssignment(">>>=", 1, Associativity.RIGHT_TO_LEFT, byte.class,	(a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, applicabilityPredicate);
		registerOperatorWithAssignment(">>>=", 1, Associativity.RIGHT_TO_LEFT, short.class,	(a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, applicabilityPredicate);
		registerOperatorWithAssignment(">>>=", 1, Associativity.RIGHT_TO_LEFT, int.class,		(a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, applicabilityPredicate);
		registerOperatorWithAssignment(">>>=", 1, Associativity.RIGHT_TO_LEFT, long.class,	(a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, applicabilityPredicate);
	}

	private void registerNumericOperator(String operator, int precedence, Associativity associativity, BiFunction<Character, Character, Integer> charImpl, BiFunction<Byte, Byte, Integer> byteImpl, BiFunction<Short, Short, Integer> shortImpl, BiFunction<Integer, Integer, Integer> intImpl, BiFunction<Long, Long, Long> longImpl, BiFunction<Float, Float, Float> floatImpl, BiFunction<Double, Double, Double> doubleImpl) {
		registerOperator(operator, precedence, associativity, char.class,		int.class,		charImpl);
		registerOperator(operator, precedence, associativity, byte.class,		int.class,		byteImpl);
		registerOperator(operator, precedence, associativity, short.class,	int.class,		shortImpl);
		registerOperator(operator, precedence, associativity, int.class,		int.class,		intImpl);
		registerOperator(operator, precedence, associativity, long.class,		long.class,		longImpl);
		registerOperator(operator, precedence, associativity, float.class,	float.class,	floatImpl);
		registerOperator(operator, precedence, associativity, double.class,	double.class,	doubleImpl);
	}

	private void registerShiftOperator(String operator, int precedence, Associativity associativity, BiFunction<Character, Long, Integer> charImpl, BiFunction<Byte, Long, Integer> byteImpl, BiFunction<Short, Long, Integer> shortImpl, BiFunction<Integer, Long, Integer> intImpl, BiFunction<Long, Long, Long> longImpl) {
		registerOperator(operator, precedence, associativity, char.class, 	long.class,	int.class,	charImpl);
		registerOperator(operator, precedence, associativity, byte.class, 	long.class,	int.class,	byteImpl);
		registerOperator(operator, precedence, associativity, short.class, 	long.class,	int.class,	shortImpl);
		registerOperator(operator, precedence, associativity, int.class, 	long.class,	int.class,	intImpl);
		registerOperator(operator, precedence, associativity, long.class,	long.class,	long.class,	longImpl);
	}

	private void registerComparisonOperator(String operator, int precedence, Associativity associativity, BiFunction<Character, Character, Boolean> charImpl, BiFunction<Byte, Byte, Boolean> byteImpl, BiFunction<Short, Short, Boolean> shortImpl, BiFunction<Integer, Integer, Boolean> intImpl, BiFunction<Long, Long, Boolean> longImpl, BiFunction<Float, Float, Boolean> floatImpl, BiFunction<Double, Double, Boolean> doubleImpl) {
		registerComparisonOperator(operator, precedence, associativity, char.class,		charImpl);
		registerComparisonOperator(operator, precedence, associativity, byte.class,		byteImpl);
		registerComparisonOperator(operator, precedence, associativity, short.class,	shortImpl);
		registerComparisonOperator(operator, precedence, associativity, int.class,		intImpl);
		registerComparisonOperator(operator, precedence, associativity, long.class,		longImpl);
		registerComparisonOperator(operator, precedence, associativity, float.class,	floatImpl);
		registerComparisonOperator(operator, precedence, associativity, double.class,	doubleImpl);
	}

	private void registerEqualityComparisonOperator(String operator, int precedence, Associativity associativity, BiFunction<Boolean, Boolean, Boolean> booleanImpl, BiFunction<Character, Character, Boolean> charImpl, BiFunction<Byte, Byte, Boolean> byteImpl, BiFunction<Short, Short, Boolean> shortImpl, BiFunction<Integer, Integer, Boolean> intImpl, BiFunction<Long, Long, Boolean> longImpl, BiFunction<Float, Float, Boolean> floatImpl, BiFunction<Double, Double, Boolean> doubleImpl, BiFunction<Object, Object, Boolean> objectImpl) {
		// Primitive comparisons can only be performed if one of the operand types is primitive
		registerComparisonOperator(operator, precedence, associativity, boolean.class,	booleanImpl,	(lhsType, rhsType) -> ReflectionUtils.isPrimitive(lhsType) || ReflectionUtils.isPrimitive(rhsType));
		registerComparisonOperator(operator, precedence, associativity, char.class,		charImpl,		(lhsType, rhsType) -> ReflectionUtils.isPrimitive(lhsType) || ReflectionUtils.isPrimitive(rhsType));
		registerComparisonOperator(operator, precedence, associativity, byte.class,		byteImpl,		(lhsType, rhsType) -> ReflectionUtils.isPrimitive(lhsType) || ReflectionUtils.isPrimitive(rhsType));
		registerComparisonOperator(operator, precedence, associativity, short.class,	shortImpl,		(lhsType, rhsType) -> ReflectionUtils.isPrimitive(lhsType) || ReflectionUtils.isPrimitive(rhsType));
		registerComparisonOperator(operator, precedence, associativity, int.class,		intImpl,		(lhsType, rhsType) -> ReflectionUtils.isPrimitive(lhsType) || ReflectionUtils.isPrimitive(rhsType));
		registerComparisonOperator(operator, precedence, associativity, long.class,		longImpl,		(lhsType, rhsType) -> ReflectionUtils.isPrimitive(lhsType) || ReflectionUtils.isPrimitive(rhsType));
		registerComparisonOperator(operator, precedence, associativity, float.class,	floatImpl,		(lhsType, rhsType) -> ReflectionUtils.isPrimitive(lhsType) || ReflectionUtils.isPrimitive(rhsType));
		registerComparisonOperator(operator, precedence, associativity, double.class,	doubleImpl,		(lhsType, rhsType) -> ReflectionUtils.isPrimitive(lhsType) || ReflectionUtils.isPrimitive(rhsType));

		/*
		 * Instance comparisons can only be performed if both operand types are not primitive. Additionally,
		 * if both operand types are not the "type of null", then one operand type must be convertible to
		 * the other operand type.
		 */
		registerComparisonOperator(operator, precedence, associativity, Object.class,	objectImpl, (lhsType, rhsType) -> {
			if (ReflectionUtils.isPrimitive(lhsType) || ReflectionUtils.isPrimitive(rhsType)) {
				return false;
			} else if (lhsType == InfoProvider.NO_TYPE || rhsType == InfoProvider.NO_TYPE) {
				return true;
			} else {
				return lhsType.isAssignableFrom(rhsType) || rhsType.isAssignableFrom(lhsType);
			}
		});
	}

	private void registerBitOperator(String operator, int precedence, Associativity associativity, BiFunction<Boolean, Boolean, Boolean> booleanBooleanImpl, BiFunction<Character, Integer, Integer> charIntImpl, BiFunction<Byte, Integer, Integer> byteIntImpl, BiFunction<Short, Integer, Integer> shortIntImpl, BiFunction<Integer, Integer, Integer> intIntImpl, BiFunction<Long, Long, Long> longLongImpl) {
		registerOperator(operator, precedence, associativity, boolean.class, 	boolean.class,		boolean.class,	booleanBooleanImpl);
		registerOperator(operator, precedence, associativity, char.class, 		int.class,			int.class,	charIntImpl);
		registerOperator(operator, precedence, associativity, byte.class, 		int.class,			int.class,	byteIntImpl);
		registerOperator(operator, precedence, associativity, short.class, 		int.class,			int.class,	shortIntImpl);
		registerOperator(operator, precedence, associativity, int.class, 		int.class,			int.class,	intIntImpl);
		registerOperator(operator, precedence, associativity, long.class,		long.class,			long.class,	longLongImpl);
	}

	private <T> void registerOperatorWithAssignment(String operator, int precedence, Associativity associativity, Class<T> lhsType, BiFunction<T, Character, ?> charImpl, BiFunction<T, Byte, ?> byteImpl, BiFunction<T, Short, ?> shortImpl, BiFunction<T, Integer, ?> intImpl, BiFunction<T, Long, ?> longImpl, BiFunction<T, Float, ?> floatImpl, BiFunction<T, Double, ?> doubleImpl, BiPredicate<Class<?>, Class<?>> applicableToOperandTypesPredicate) {
		registerOperatorWithAssignment(operator, precedence, associativity, lhsType, charImpl, byteImpl, shortImpl, intImpl, longImpl, applicableToOperandTypesPredicate);

		registerOperator(operator, precedence, associativity, lhsType, float.class,		lhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> ReflectionUtils.convertTo(floatImpl.apply(a, b), lhsType, true), applicableToOperandTypesPredicate);
		registerOperator(operator, precedence, associativity, lhsType, double.class,	lhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> ReflectionUtils.convertTo(doubleImpl.apply(a, b), lhsType, true), applicableToOperandTypesPredicate);
	}

	private <T> void registerOperatorWithAssignment(String operator, int precedence, Associativity associativity, Class<T> lhsType, BiFunction<T, Character, ?> charImpl, BiFunction<T, Byte, ?> byteImpl, BiFunction<T, Short, ?> shortImpl, BiFunction<T, Integer, ?> intImpl, BiFunction<T, Long, ?> longImpl, BiPredicate<Class<?>, Class<?>> applicableToOperandTypesPredicate) {
		registerOperator(operator, precedence, associativity, lhsType, char.class,		lhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> ReflectionUtils.convertTo(charImpl.apply(a, b), lhsType, true), applicableToOperandTypesPredicate);
		registerOperator(operator, precedence, associativity, lhsType, byte.class,		lhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> ReflectionUtils.convertTo(byteImpl.apply(a, b), lhsType, true), applicableToOperandTypesPredicate);
		registerOperator(operator, precedence, associativity, lhsType, short.class,		lhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> ReflectionUtils.convertTo(shortImpl.apply(a, b), lhsType, true), applicableToOperandTypesPredicate);
		registerOperator(operator, precedence, associativity, lhsType, int.class,		lhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> ReflectionUtils.convertTo(intImpl.apply(a, b), lhsType, true), applicableToOperandTypesPredicate);
		registerOperator(operator, precedence, associativity, lhsType, long.class,		lhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> ReflectionUtils.convertTo(longImpl.apply(a, b), lhsType, true), applicableToOperandTypesPredicate);
	}

	private <O> void registerComparisonOperator(String operator, int precedence, Associativity associativity, Class<O> operandType, BiFunction<O, O, Boolean> implementation) {
		registerOperator(operator, precedence, associativity, operandType, boolean.class, implementation);
	}

	private <O> void registerComparisonOperator(String operator, int precedence, Associativity associativity, Class<O> operandType, BiFunction<O, O, Boolean> implementation, BiPredicate<Class<? extends O>, Class<? extends O>> applicableToOperandTypesPredicate) {
		BinaryOperatorInfo operatorInfo = new BinaryOperatorInfoBuilder<>(operator, precedence, associativity, operandType, operandType, boolean.class, implementation)
			.restrictApplicability(applicableToOperandTypesPredicate)
			.build();
		register(operatorInfo);
	}

	private <O, RESULT> void registerOperator(String operator, int precedence, Associativity associativity, Class<O> operandType, Class<RESULT> resultType, BiFunction<O, O, RESULT> implementation) {
		registerOperator(operator, precedence, associativity, operandType, operandType, resultType, implementation);
	}

	private <L, R, RESULT> void registerOperator(String operator, int precedence, Associativity associativity, Class<L> lhsOperandType, Class<R> rhsOperandType, Class<RESULT> resultType, BiFunction<L, R, RESULT> implementation) {
		BinaryOperatorInfo operatorInfo = new BinaryOperatorInfoBuilder<>(operator, precedence, associativity, lhsOperandType, rhsOperandType, resultType, implementation)
			.build();
		register(operatorInfo);
	}

	private <L, R, RESULT> void registerOperator(String operator, int precedence, Associativity associativity, Class<L> lhsOperandType, Class<R> rhsOperandType, Class<RESULT> resultType, BinaryOperatorMode operatorMode, BiFunction<L, R, RESULT> implementation) {
		BinaryOperatorInfo operatorInfo = new BinaryOperatorInfoBuilder<>(operator, precedence, associativity, lhsOperandType, rhsOperandType, resultType, implementation)
			.operatorMode(operatorMode)
			.build();
		register(operatorInfo);
	}

	private <L, R, RESULT> void registerOperator(String operator, int precedence, Associativity associativity, Class<L> lhsOperandType, Class<R> rhsOperandType, Class<RESULT> resultType, BinaryOperatorMode operatorMode, BiFunction<L, R, RESULT> implementation, BiPredicate<Class<?>, Class<?>> applicableToOperandTypesPredicate) {
		BinaryOperatorInfo operatorInfo = new BinaryOperatorInfoBuilder<>(operator, precedence, associativity, lhsOperandType, rhsOperandType, resultType, implementation)
			.operatorMode(operatorMode)
			.restrictApplicability(applicableToOperandTypesPredicate)
			.build();
		register(operatorInfo);
	}

	private <L, R, RESULT> void registerOperator(String operator, int precedence, Associativity associativity, Class<L> lhsOperandType, Class<R> rhsOperandType, Class<RESULT> resultType, BinaryOperatorMode operatorMode, BiFunction<L, R, RESULT> implementation, Function<L, NullableOptional<RESULT>> shortCircuitImplementation) {
		BinaryOperatorInfo operatorInfo = new BinaryOperatorInfoBuilder<>(operator, precedence, associativity, lhsOperandType, rhsOperandType, resultType, implementation)
			.operatorMode(operatorMode)
			.shortCircuitImplementation(shortCircuitImplementation)
			.build();
		register(operatorInfo);
	}

	private <L, R, RESULT> void registerOperator(String operator, int precedence, Associativity associativity, Class<L> lhsOperandType, Class<R> rhsOperandType, BiFunction<Class<? extends L>, Class<? extends R>, Class<? extends RESULT>> resultTypeProvider, BinaryOperatorMode operatorMode, BiFunction<L, R, RESULT> implementation, BiPredicate<Class<? extends L>, Class<? extends R>> applicableToOperandTypesPredicate) {
		BinaryOperatorInfo operatorInfo = new BinaryOperatorInfoBuilder<>(operator, precedence, associativity, lhsOperandType, rhsOperandType, resultTypeProvider, implementation)
			.operatorMode(operatorMode)
			.restrictApplicability(applicableToOperandTypesPredicate)
			.build();
		register(operatorInfo);
	}
}
