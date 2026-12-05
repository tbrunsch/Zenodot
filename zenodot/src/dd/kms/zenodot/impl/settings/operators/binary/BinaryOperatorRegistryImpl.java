package dd.kms.zenodot.impl.settings.operators.binary;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import dd.kms.zenodot.api.common.NullableOptional;
import dd.kms.zenodot.api.common.ReflectionUtils;
import dd.kms.zenodot.api.settings.operators.OperatorException;
import dd.kms.zenodot.api.settings.operators.binary.*;
import dd.kms.zenodot.framework.wrappers.InfoProvider;
import dd.kms.zenodot.impl.overloadresolution.OverloadResolver;

import java.util.*;
import java.util.function.BiFunction;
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
		Map<BinaryOperatorOperandTypePreprocessor.OperandTypes, OverloadResolver<BinaryOperatorInfo>> overloadResolvers = new HashMap<>();
		Collection<BinaryOperatorInfo> operatorInfos = getOperatorInfos(operator);
		for (BinaryOperatorInfo operatorInfo : operatorInfos) {
			BinaryOperatorOperandTypePreprocessor operandTypePreprocessor = operatorInfo.getOperandTypePreprocessor();
			BinaryOperatorOperandTypePreprocessor.OperandTypes operandTypes;
			try {
				operandTypes = operandTypePreprocessor.getOperandTypesToApply(lhsOperandType, rhsOperandType);
			} catch (OperatorException e) {
				// operator not applicable
				continue;
			}
			OverloadResolver<BinaryOperatorInfo> overloadResolver = overloadResolvers.computeIfAbsent(operandTypes, types -> new OverloadResolver<>(types.lhsType, types.rhsType));
			overloadResolver.registerRegularOverload(operatorInfo, operatorInfo.getLhsOperandType(), operatorInfo.getRhsOperandType());
		}

		List<BinaryOperatorInfo> bestMatchingOperatorInfos = overloadResolvers.values().stream()
			.flatMap(resolver -> resolver.getBestMatchingOverloads().stream())
			.collect(Collectors.toList());
		int size = bestMatchingOperatorInfos.size();
		if (size == 0) {
			throw new OperatorException("Binary operator '" + operator + "' cannot be applied to " + InfoProvider.getTypeDescription(lhsOperandType) + " and " + InfoProvider.getTypeDescription(rhsOperandType));
		} else if (size > 1) {
			Class<?> lhsOperandType1 = bestMatchingOperatorInfos.get(0).getLhsOperandType();
			Class<?> rhsOperandType1 = bestMatchingOperatorInfos.get(0).getRhsOperandType();
			Class<?> lhsOperandType2 = bestMatchingOperatorInfos.get(1).getLhsOperandType();
			Class<?> rhsOperandType2 = bestMatchingOperatorInfos.get(1).getRhsOperandType();
			throw new OperatorException("Binary operator '" + operator + "' is ambiguous for " + InfoProvider.getTypeDescription(lhsOperandType) + " and " + InfoProvider.getTypeDescription(rhsOperandType) + ": Implementations are available for ('" + InfoProvider.getTypeDescription(lhsOperandType1) + "', '" + InfoProvider.getTypeDescription(rhsOperandType1) + "') and ('" + InfoProvider.getTypeDescription(lhsOperandType2) + "', '" + InfoProvider.getTypeDescription(rhsOperandType2) + "')");
		} else {
			return bestMatchingOperatorInfos.get(0);
		}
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
		BinaryOperatorOperandTypePreprocessor leftOrRightTypeString = BinaryOperatorOperandTypePreprocessor.AS_IS.withCondition((lhsType, rhsType) -> lhsType == String.class || rhsType == String.class);
		registerOperator("+", 11, Associativity.LEFT_TO_RIGHT, Object.class, Object.class, leftOrRightTypeString, String.class, BinaryOperatorMode.RETURN_RESULT, (s1, s2) -> String.valueOf(s1) + String.valueOf(s2));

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
		registerOperator("&&", 4, Associativity.LEFT_TO_RIGHT, boolean.class, boolean.class, BinaryOperatorOperandTypePreprocessor.UNBOXED, boolean.class, BinaryOperatorMode.RETURN_RESULT, (a, b) -> a && b, a -> a ? NullableOptional.empty() : NullableOptional.of(false));
		return this;
	}

	@Override
	public BinaryOperatorRegistry registerBinaryOperators3() {
		registerOperator("||", 3, Associativity.LEFT_TO_RIGHT, boolean.class, boolean.class, BinaryOperatorOperandTypePreprocessor.UNBOXED, boolean.class, BinaryOperatorMode.RETURN_RESULT, (a, b) -> a || b, a -> a ? NullableOptional.of(true) : NullableOptional.empty());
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
		BinaryOperatorOperandTypePreprocessor noPrimitiveLhsAssignable = BinaryOperatorOperandTypePreprocessor.AS_IS.withCondition((lhsType, rhsType) ->
			!ReflectionUtils.isPrimitive(lhsType)
			&& ReflectionUtils.isConvertibleTo(rhsType, lhsType, false, false)
		);
		registerOperator("=", 1, Associativity.RIGHT_TO_LEFT, Object.class, Object.class, noPrimitiveLhsAssignable, (lhsType, rhsType) -> rhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> b);

		BinaryOperatorOperandTypePreprocessor primitiveLhs = BinaryOperatorOperandTypePreprocessor.UNBOXED.withCondition((lhsType, rhsType) -> ReflectionUtils.isPrimitive(lhsType));
		registerOperator("=", 1, Associativity.RIGHT_TO_LEFT, boolean.class, boolean.class, primitiveLhs, (lhsType, rhsType) -> rhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> b);
		registerOperator("=", 1, Associativity.RIGHT_TO_LEFT, char.class, char.class, primitiveLhs, (lhsType, rhsType) -> rhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> b);
		registerOperator("=", 1, Associativity.RIGHT_TO_LEFT, byte.class, byte.class, primitiveLhs, (lhsType, rhsType) -> rhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> b);
		registerOperator("=", 1, Associativity.RIGHT_TO_LEFT, short.class, short.class, primitiveLhs, (lhsType, rhsType) -> rhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> b);
		registerOperator("=", 1, Associativity.RIGHT_TO_LEFT, int.class, int.class, primitiveLhs, (lhsType, rhsType) -> rhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> b);
		registerOperator("=", 1, Associativity.RIGHT_TO_LEFT, long.class, long.class, primitiveLhs, (lhsType, rhsType) -> rhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> b);
		registerOperator("=", 1, Associativity.RIGHT_TO_LEFT, float.class, float.class, primitiveLhs, (lhsType, rhsType) -> rhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> b);
		registerOperator("=", 1, Associativity.RIGHT_TO_LEFT, double.class, double.class, primitiveLhs, (lhsType, rhsType) -> rhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> b);
	}

	private void registerNumericOperatorsWithAssignment() {
		BinaryOperatorOperandTypePreprocessor numericOperatorWithAssignmentApplicable = BinaryOperatorOperandTypePreprocessor.UNBOXED.withCondition((lhsType, rhsType) ->
			lhsType.isPrimitive()
			|| ReflectionUtils.isPrimitiveConvertibleTo(int.class, lhsType, false, true)
				&& ReflectionUtils.isPrimitiveConvertibleTo(rhsType, lhsType, false, true)
		);
		registerOperatorWithAssignment("+=", 1, Associativity.RIGHT_TO_LEFT, char.class,		numericOperatorWithAssignmentApplicable, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b);
		registerOperatorWithAssignment("+=", 1, Associativity.RIGHT_TO_LEFT, byte.class,		numericOperatorWithAssignmentApplicable, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b);
		registerOperatorWithAssignment("+=", 1, Associativity.RIGHT_TO_LEFT, short.class,	numericOperatorWithAssignmentApplicable, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b);
		registerOperatorWithAssignment("+=", 1, Associativity.RIGHT_TO_LEFT, int.class,		numericOperatorWithAssignmentApplicable, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b);
		registerOperatorWithAssignment("+=", 1, Associativity.RIGHT_TO_LEFT, long.class,		numericOperatorWithAssignmentApplicable, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b);
		registerOperatorWithAssignment("+=", 1, Associativity.RIGHT_TO_LEFT, float.class,	numericOperatorWithAssignmentApplicable, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b);
		registerOperatorWithAssignment("+=", 1, Associativity.RIGHT_TO_LEFT, double.class,	numericOperatorWithAssignmentApplicable, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b, (a, b) -> a + b);

		registerOperatorWithAssignment("-=", 1, Associativity.RIGHT_TO_LEFT, char.class,		numericOperatorWithAssignmentApplicable, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b);
		registerOperatorWithAssignment("-=", 1, Associativity.RIGHT_TO_LEFT, byte.class,		numericOperatorWithAssignmentApplicable, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b);
		registerOperatorWithAssignment("-=", 1, Associativity.RIGHT_TO_LEFT, short.class,	numericOperatorWithAssignmentApplicable, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b);
		registerOperatorWithAssignment("-=", 1, Associativity.RIGHT_TO_LEFT, int.class,		numericOperatorWithAssignmentApplicable, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b);
		registerOperatorWithAssignment("-=", 1, Associativity.RIGHT_TO_LEFT, long.class,		numericOperatorWithAssignmentApplicable, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b);
		registerOperatorWithAssignment("-=", 1, Associativity.RIGHT_TO_LEFT, float.class,	numericOperatorWithAssignmentApplicable, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b);
		registerOperatorWithAssignment("-=", 1, Associativity.RIGHT_TO_LEFT, double.class,	numericOperatorWithAssignmentApplicable, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b, (a, b) -> a - b);

		registerOperatorWithAssignment("*=", 1, Associativity.RIGHT_TO_LEFT, char.class,		numericOperatorWithAssignmentApplicable, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b);
		registerOperatorWithAssignment("*=", 1, Associativity.RIGHT_TO_LEFT, byte.class,		numericOperatorWithAssignmentApplicable, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b);
		registerOperatorWithAssignment("*=", 1, Associativity.RIGHT_TO_LEFT, short.class,	numericOperatorWithAssignmentApplicable, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b);
		registerOperatorWithAssignment("*=", 1, Associativity.RIGHT_TO_LEFT, int.class,		numericOperatorWithAssignmentApplicable, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b);
		registerOperatorWithAssignment("*=", 1, Associativity.RIGHT_TO_LEFT, long.class,		numericOperatorWithAssignmentApplicable, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b);
		registerOperatorWithAssignment("*=", 1, Associativity.RIGHT_TO_LEFT, float.class,	numericOperatorWithAssignmentApplicable, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b);
		registerOperatorWithAssignment("*=", 1, Associativity.RIGHT_TO_LEFT, double.class,	numericOperatorWithAssignmentApplicable, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b, (a, b) -> a * b);

		registerOperatorWithAssignment("/=", 1, Associativity.RIGHT_TO_LEFT, char.class,		numericOperatorWithAssignmentApplicable, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b);
		registerOperatorWithAssignment("/=", 1, Associativity.RIGHT_TO_LEFT, byte.class,		numericOperatorWithAssignmentApplicable, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b);
		registerOperatorWithAssignment("/=", 1, Associativity.RIGHT_TO_LEFT, short.class,	numericOperatorWithAssignmentApplicable, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b);
		registerOperatorWithAssignment("/=", 1, Associativity.RIGHT_TO_LEFT, int.class,		numericOperatorWithAssignmentApplicable, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b);
		registerOperatorWithAssignment("/=", 1, Associativity.RIGHT_TO_LEFT, long.class,		numericOperatorWithAssignmentApplicable, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b);
		registerOperatorWithAssignment("/=", 1, Associativity.RIGHT_TO_LEFT, float.class,	numericOperatorWithAssignmentApplicable, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b);
		registerOperatorWithAssignment("/=", 1, Associativity.RIGHT_TO_LEFT, double.class,	numericOperatorWithAssignmentApplicable, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b, (a, b) -> a / b);

		registerOperatorWithAssignment("%=", 1, Associativity.RIGHT_TO_LEFT, char.class,		numericOperatorWithAssignmentApplicable, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b);
		registerOperatorWithAssignment("%=", 1, Associativity.RIGHT_TO_LEFT, byte.class,		numericOperatorWithAssignmentApplicable, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b);
		registerOperatorWithAssignment("%=", 1, Associativity.RIGHT_TO_LEFT, short.class,	numericOperatorWithAssignmentApplicable, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b);
		registerOperatorWithAssignment("%=", 1, Associativity.RIGHT_TO_LEFT, int.class,		numericOperatorWithAssignmentApplicable, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b);
		registerOperatorWithAssignment("%=", 1, Associativity.RIGHT_TO_LEFT, long.class,		numericOperatorWithAssignmentApplicable, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b);
		registerOperatorWithAssignment("%=", 1, Associativity.RIGHT_TO_LEFT, float.class,	numericOperatorWithAssignmentApplicable, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b);
		registerOperatorWithAssignment("%=", 1, Associativity.RIGHT_TO_LEFT, double.class,	numericOperatorWithAssignmentApplicable, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b, (a, b) -> a % b);
	}

	private void registerStringConcatenationOperatorWithAssignment() {
		BinaryOperatorOperandTypePreprocessor lhsNotNull = BinaryOperatorOperandTypePreprocessor.AS_IS.withCondition((lhsClass, rhsClass) -> lhsClass != InfoProvider.NO_TYPE);
		registerOperator("+=", 1, Associativity.RIGHT_TO_LEFT, String.class, Object.class, lhsNotNull, String.class, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> a + b);
	}

	private void registerBitOperatorsWithAssignment() {
		BinaryOperatorOperandTypePreprocessor bitOperatorWithAssignmentApplicable = BinaryOperatorOperandTypePreprocessor.UNBOXED.withCondition((lhsType, rhsType) ->
			lhsType.isPrimitive()
			|| ReflectionUtils.isPrimitiveConvertibleTo(int.class, lhsType, false, true)
				&& ReflectionUtils.isPrimitiveConvertibleTo(rhsType, lhsType, false, true)
		);
		registerOperator("&=", 1, Associativity.RIGHT_TO_LEFT, boolean.class, boolean.class, BinaryOperatorOperandTypePreprocessor.AS_IS, boolean.class, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> a & b);
		registerOperatorWithAssignment("&=", 1, Associativity.RIGHT_TO_LEFT, char.class,		bitOperatorWithAssignmentApplicable, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b);
		registerOperatorWithAssignment("&=", 1, Associativity.RIGHT_TO_LEFT, byte.class,		bitOperatorWithAssignmentApplicable, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b);
		registerOperatorWithAssignment("&=", 1, Associativity.RIGHT_TO_LEFT, short.class,	bitOperatorWithAssignmentApplicable, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b);
		registerOperatorWithAssignment("&=", 1, Associativity.RIGHT_TO_LEFT, int.class,		bitOperatorWithAssignmentApplicable, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b);
		registerOperatorWithAssignment("&=", 1, Associativity.RIGHT_TO_LEFT, long.class,		bitOperatorWithAssignmentApplicable, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b, (a, b) -> a & b);

		registerOperator("^=", 1, Associativity.RIGHT_TO_LEFT, boolean.class, boolean.class, BinaryOperatorOperandTypePreprocessor.AS_IS, boolean.class, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> a ^ b);
		registerOperatorWithAssignment("^=", 1, Associativity.RIGHT_TO_LEFT, char.class,		bitOperatorWithAssignmentApplicable, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b);
		registerOperatorWithAssignment("^=", 1, Associativity.RIGHT_TO_LEFT, byte.class,		bitOperatorWithAssignmentApplicable, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b);
		registerOperatorWithAssignment("^=", 1, Associativity.RIGHT_TO_LEFT, short.class,	bitOperatorWithAssignmentApplicable, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b);
		registerOperatorWithAssignment("^=", 1, Associativity.RIGHT_TO_LEFT, int.class,		bitOperatorWithAssignmentApplicable, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b);
		registerOperatorWithAssignment("^=", 1, Associativity.RIGHT_TO_LEFT, long.class,		bitOperatorWithAssignmentApplicable, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b, (a, b) -> a ^ b);

		registerOperator("|=", 1, Associativity.RIGHT_TO_LEFT, boolean.class, boolean.class, BinaryOperatorOperandTypePreprocessor.AS_IS, boolean.class, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> a | b);
		registerOperatorWithAssignment("|=", 1, Associativity.RIGHT_TO_LEFT, char.class,		bitOperatorWithAssignmentApplicable, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b);
		registerOperatorWithAssignment("|=", 1, Associativity.RIGHT_TO_LEFT, byte.class,		bitOperatorWithAssignmentApplicable, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b);
		registerOperatorWithAssignment("|=", 1, Associativity.RIGHT_TO_LEFT, short.class,	bitOperatorWithAssignmentApplicable, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b);
		registerOperatorWithAssignment("|=", 1, Associativity.RIGHT_TO_LEFT, int.class,		bitOperatorWithAssignmentApplicable, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b);
		registerOperatorWithAssignment("|=", 1, Associativity.RIGHT_TO_LEFT, long.class,		bitOperatorWithAssignmentApplicable, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b, (a, b) -> a | b);
	}

	private void registerShiftOperatorsWithAssignment() {
		BinaryOperatorOperandTypePreprocessor shiftOperatorWithAssignmentApplicable = BinaryOperatorOperandTypePreprocessor.AS_IS.withCondition((lhsType, rhsType) -> {
			if (lhsType.isPrimitive()) {
				return true;
			}
			Class<?> primitiveLhsType = ReflectionUtils.getPrimitiveClass(lhsType);
			return ReflectionUtils.isPrimitiveConvertibleTo(int.class, primitiveLhsType, false, false);
		});
		registerOperatorWithAssignment("<<=", 1, Associativity.RIGHT_TO_LEFT, char.class,	shiftOperatorWithAssignmentApplicable, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b);
		registerOperatorWithAssignment("<<=", 1, Associativity.RIGHT_TO_LEFT, byte.class,	shiftOperatorWithAssignmentApplicable, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b);
		registerOperatorWithAssignment("<<=", 1, Associativity.RIGHT_TO_LEFT, short.class,	shiftOperatorWithAssignmentApplicable, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b);
		registerOperatorWithAssignment("<<=", 1, Associativity.RIGHT_TO_LEFT, int.class,		shiftOperatorWithAssignmentApplicable, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b);
		registerOperatorWithAssignment("<<=", 1, Associativity.RIGHT_TO_LEFT, long.class,	shiftOperatorWithAssignmentApplicable, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b, (a, b) -> a << b);

		registerOperatorWithAssignment(">>=", 1, Associativity.RIGHT_TO_LEFT, char.class,	shiftOperatorWithAssignmentApplicable, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b);
		registerOperatorWithAssignment(">>=", 1, Associativity.RIGHT_TO_LEFT, byte.class,	shiftOperatorWithAssignmentApplicable, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b);
		registerOperatorWithAssignment(">>=", 1, Associativity.RIGHT_TO_LEFT, short.class,	shiftOperatorWithAssignmentApplicable, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b);
		registerOperatorWithAssignment(">>=", 1, Associativity.RIGHT_TO_LEFT, int.class,		shiftOperatorWithAssignmentApplicable, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b);
		registerOperatorWithAssignment(">>=", 1, Associativity.RIGHT_TO_LEFT, long.class,	shiftOperatorWithAssignmentApplicable, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b, (a, b) -> a >> b);

		registerOperatorWithAssignment(">>>=", 1, Associativity.RIGHT_TO_LEFT, char.class,	shiftOperatorWithAssignmentApplicable, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b);
		registerOperatorWithAssignment(">>>=", 1, Associativity.RIGHT_TO_LEFT, byte.class,	shiftOperatorWithAssignmentApplicable, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b);
		registerOperatorWithAssignment(">>>=", 1, Associativity.RIGHT_TO_LEFT, short.class,	shiftOperatorWithAssignmentApplicable, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b);
		registerOperatorWithAssignment(">>>=", 1, Associativity.RIGHT_TO_LEFT, int.class,	shiftOperatorWithAssignmentApplicable, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b);
		registerOperatorWithAssignment(">>>=", 1, Associativity.RIGHT_TO_LEFT, long.class,	shiftOperatorWithAssignmentApplicable, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b, (a, b) -> a >>> b);
	}

	private void registerNumericOperator(String operator, int precedence, Associativity associativity, BiFunction<Character, Character, Integer> charImpl, BiFunction<Byte, Byte, Integer> byteImpl, BiFunction<Short, Short, Integer> shortImpl, BiFunction<Integer, Integer, Integer> intImpl, BiFunction<Long, Long, Long> longImpl, BiFunction<Float, Float, Float> floatImpl, BiFunction<Double, Double, Double> doubleImpl) {
		registerOperator(operator, precedence, associativity, char.class,	BinaryOperatorOperandTypePreprocessor.UNBOXED, int.class,		charImpl);
		registerOperator(operator, precedence, associativity, byte.class,	BinaryOperatorOperandTypePreprocessor.UNBOXED, int.class,		byteImpl);
		registerOperator(operator, precedence, associativity, short.class,	BinaryOperatorOperandTypePreprocessor.UNBOXED, int.class,		shortImpl);
		registerOperator(operator, precedence, associativity, int.class,	BinaryOperatorOperandTypePreprocessor.UNBOXED, int.class,		intImpl);
		registerOperator(operator, precedence, associativity, long.class,	BinaryOperatorOperandTypePreprocessor.UNBOXED, long.class,		longImpl);
		registerOperator(operator, precedence, associativity, float.class,	BinaryOperatorOperandTypePreprocessor.UNBOXED, float.class,		floatImpl);
		registerOperator(operator, precedence, associativity, double.class,	BinaryOperatorOperandTypePreprocessor.UNBOXED, double.class,	doubleImpl);
	}

	private void registerShiftOperator(String operator, int precedence, Associativity associativity, BiFunction<Character, Long, Integer> charImpl, BiFunction<Byte, Long, Integer> byteImpl, BiFunction<Short, Long, Integer> shortImpl, BiFunction<Integer, Long, Integer> intImpl, BiFunction<Long, Long, Long> longImpl) {
		registerOperator(operator, precedence, associativity, char.class, 	long.class,	BinaryOperatorOperandTypePreprocessor.UNBOXED, int.class,	charImpl);
		registerOperator(operator, precedence, associativity, byte.class, 	long.class,	BinaryOperatorOperandTypePreprocessor.UNBOXED, int.class,	byteImpl);
		registerOperator(operator, precedence, associativity, short.class, 	long.class,	BinaryOperatorOperandTypePreprocessor.UNBOXED, int.class,	shortImpl);
		registerOperator(operator, precedence, associativity, int.class, 	long.class,	BinaryOperatorOperandTypePreprocessor.UNBOXED, int.class,	intImpl);
		registerOperator(operator, precedence, associativity, long.class,	long.class,	BinaryOperatorOperandTypePreprocessor.UNBOXED, long.class,	longImpl);
	}

	private void registerComparisonOperator(String operator, int precedence, Associativity associativity, BiFunction<Character, Character, Boolean> charImpl, BiFunction<Byte, Byte, Boolean> byteImpl, BiFunction<Short, Short, Boolean> shortImpl, BiFunction<Integer, Integer, Boolean> intImpl, BiFunction<Long, Long, Boolean> longImpl, BiFunction<Float, Float, Boolean> floatImpl, BiFunction<Double, Double, Boolean> doubleImpl) {
		registerComparisonOperator(operator, precedence, associativity, char.class,		BinaryOperatorOperandTypePreprocessor.UNBOXED, charImpl);
		registerComparisonOperator(operator, precedence, associativity, byte.class,		BinaryOperatorOperandTypePreprocessor.UNBOXED, byteImpl);
		registerComparisonOperator(operator, precedence, associativity, short.class,	BinaryOperatorOperandTypePreprocessor.UNBOXED, shortImpl);
		registerComparisonOperator(operator, precedence, associativity, int.class,		BinaryOperatorOperandTypePreprocessor.UNBOXED, intImpl);
		registerComparisonOperator(operator, precedence, associativity, long.class,		BinaryOperatorOperandTypePreprocessor.UNBOXED, longImpl);
		registerComparisonOperator(operator, precedence, associativity, float.class,	BinaryOperatorOperandTypePreprocessor.UNBOXED, floatImpl);
		registerComparisonOperator(operator, precedence, associativity, double.class,	BinaryOperatorOperandTypePreprocessor.UNBOXED, doubleImpl);
	}

	private void registerEqualityComparisonOperator(String operator, int precedence, Associativity associativity, BiFunction<Boolean, Boolean, Boolean> booleanImpl, BiFunction<Character, Character, Boolean> charImpl, BiFunction<Byte, Byte, Boolean> byteImpl, BiFunction<Short, Short, Boolean> shortImpl, BiFunction<Integer, Integer, Boolean> intImpl, BiFunction<Long, Long, Boolean> longImpl, BiFunction<Float, Float, Boolean> floatImpl, BiFunction<Double, Double, Boolean> doubleImpl, BiFunction<Object, Object, Boolean> objectImpl) {
		// Primitive comparisons can only be performed if one of the operand types is primitive
		BinaryOperatorOperandTypePreprocessor oneOperandPrimitive = BinaryOperatorOperandTypePreprocessor.UNBOXED.withCondition((lhsType, rhsType) -> ReflectionUtils.isPrimitive(lhsType) || ReflectionUtils.isPrimitive(rhsType));

		registerComparisonOperator(operator, precedence, associativity, boolean.class,	oneOperandPrimitive, booleanImpl);
		registerComparisonOperator(operator, precedence, associativity, char.class,		oneOperandPrimitive, charImpl);
		registerComparisonOperator(operator, precedence, associativity, byte.class,		oneOperandPrimitive, byteImpl);
		registerComparisonOperator(operator, precedence, associativity, short.class,	oneOperandPrimitive, shortImpl);
		registerComparisonOperator(operator, precedence, associativity, int.class,		oneOperandPrimitive, intImpl);
		registerComparisonOperator(operator, precedence, associativity, long.class,		oneOperandPrimitive, longImpl);
		registerComparisonOperator(operator, precedence, associativity, float.class,	oneOperandPrimitive, floatImpl);
		registerComparisonOperator(operator, precedence, associativity, double.class,	oneOperandPrimitive, doubleImpl);

		/*
		 * Instance comparisons can only be performed if both operand types are not primitive. Additionally,
		 * if both operand types are not the "type of null", then one operand type must be convertible to
		 * the other operand type.
		 */
		BinaryOperatorOperandTypePreprocessor instanceComparisonPossible = BinaryOperatorOperandTypePreprocessor.AS_IS.withCondition((lhsType, rhsType) ->
			!ReflectionUtils.isPrimitive(lhsType) && !ReflectionUtils.isPrimitive(rhsType)
			&& (lhsType == InfoProvider.NO_TYPE
				|| rhsType == InfoProvider.NO_TYPE
				|| lhsType.isAssignableFrom(rhsType)
				|| rhsType.isAssignableFrom(lhsType))
		);
		registerComparisonOperator(operator, precedence, associativity, Object.class, instanceComparisonPossible, objectImpl);
	}

	private void registerBitOperator(String operator, int precedence, Associativity associativity, BiFunction<Boolean, Boolean, Boolean> booleanBooleanImpl, BiFunction<Character, Integer, Integer> charIntImpl, BiFunction<Byte, Integer, Integer> byteIntImpl, BiFunction<Short, Integer, Integer> shortIntImpl, BiFunction<Integer, Integer, Integer> intIntImpl, BiFunction<Long, Long, Long> longLongImpl) {
		registerOperator(operator, precedence, associativity, boolean.class, 	boolean.class,		BinaryOperatorOperandTypePreprocessor.UNBOXED, boolean.class,	booleanBooleanImpl);
		registerOperator(operator, precedence, associativity, char.class, 		int.class,			BinaryOperatorOperandTypePreprocessor.UNBOXED, int.class,	charIntImpl);
		registerOperator(operator, precedence, associativity, byte.class, 		int.class,			BinaryOperatorOperandTypePreprocessor.UNBOXED, int.class,	byteIntImpl);
		registerOperator(operator, precedence, associativity, short.class, 		int.class,			BinaryOperatorOperandTypePreprocessor.UNBOXED, int.class,	shortIntImpl);
		registerOperator(operator, precedence, associativity, int.class, 		int.class,			BinaryOperatorOperandTypePreprocessor.UNBOXED, int.class,	intIntImpl);
		registerOperator(operator, precedence, associativity, long.class,		long.class,			BinaryOperatorOperandTypePreprocessor.UNBOXED, long.class,	longLongImpl);
	}

	private <T> void registerOperatorWithAssignment(String operator, int precedence, Associativity associativity, Class<T> lhsType, BinaryOperatorOperandTypePreprocessor operandTypePreprocessor, BiFunction<T, Character, ?> charImpl, BiFunction<T, Byte, ?> byteImpl, BiFunction<T, Short, ?> shortImpl, BiFunction<T, Integer, ?> intImpl, BiFunction<T, Long, ?> longImpl, BiFunction<T, Float, ?> floatImpl, BiFunction<T, Double, ?> doubleImpl) {
		registerOperatorWithAssignment(operator, precedence, associativity, lhsType, operandTypePreprocessor, charImpl, byteImpl, shortImpl, intImpl, longImpl);

		registerOperator(operator, precedence, associativity, lhsType, float.class,		operandTypePreprocessor, lhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> ReflectionUtils.convertTo(floatImpl.apply(a, b), lhsType, true));
		registerOperator(operator, precedence, associativity, lhsType, double.class,	operandTypePreprocessor, lhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> ReflectionUtils.convertTo(doubleImpl.apply(a, b), lhsType, true));
	}

	private <T> void registerOperatorWithAssignment(String operator, int precedence, Associativity associativity, Class<T> lhsType, BinaryOperatorOperandTypePreprocessor operandTypePreprocessor, BiFunction<T, Character, ?> charImpl, BiFunction<T, Byte, ?> byteImpl, BiFunction<T, Short, ?> shortImpl, BiFunction<T, Integer, ?> intImpl, BiFunction<T, Long, ?> longImpl) {
		registerOperator(operator, precedence, associativity, lhsType, char.class,	operandTypePreprocessor, lhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> ReflectionUtils.convertTo(charImpl.apply(a, b), lhsType, true));
		registerOperator(operator, precedence, associativity, lhsType, byte.class,	operandTypePreprocessor, lhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> ReflectionUtils.convertTo(byteImpl.apply(a, b), lhsType, true));
		registerOperator(operator, precedence, associativity, lhsType, short.class,	operandTypePreprocessor, lhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> ReflectionUtils.convertTo(shortImpl.apply(a, b), lhsType, true));
		registerOperator(operator, precedence, associativity, lhsType, int.class,	operandTypePreprocessor, lhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> ReflectionUtils.convertTo(intImpl.apply(a, b), lhsType, true));
		registerOperator(operator, precedence, associativity, lhsType, long.class,	operandTypePreprocessor, lhsType, BinaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT_LEFT, (a, b) -> ReflectionUtils.convertTo(longImpl.apply(a, b), lhsType, true));
	}

	private <O> void registerComparisonOperator(String operator, int precedence, Associativity associativity, Class<O> operandType, BinaryOperatorOperandTypePreprocessor operandTypePreprocessor, BiFunction<O, O, Boolean> implementation) {
		registerOperator(operator, precedence, associativity, operandType, operandType, operandTypePreprocessor, boolean.class, implementation);
	}

	private <O, RESULT> void registerOperator(String operator, int precedence, Associativity associativity, Class<O> operandType, BinaryOperatorOperandTypePreprocessor operandTypePreprocessor, Class<RESULT> resultType, BiFunction<O, O, RESULT> implementation) {
		registerOperator(operator, precedence, associativity, operandType, operandType, operandTypePreprocessor, resultType, implementation);
	}

	private <L, R, RESULT> void registerOperator(String operator, int precedence, Associativity associativity, Class<L> lhsOperandType, Class<R> rhsOperandType, BinaryOperatorOperandTypePreprocessor operandTypePreprocessor, Class<RESULT> resultType, BiFunction<L, R, RESULT> implementation) {
		registerOperator(operator, precedence, associativity, lhsOperandType, rhsOperandType, operandTypePreprocessor, resultType, BinaryOperatorMode.RETURN_RESULT, implementation);
	}

	private <L, R, RESULT> void registerOperator(String operator, int precedence, Associativity associativity, Class<L> lhsOperandType, Class<R> rhsOperandType, BinaryOperatorOperandTypePreprocessor operandTypePreprocessor, Class<RESULT> resultType, BinaryOperatorMode operatorMode, BiFunction<L, R, RESULT> implementation) {
		registerOperator(operator, precedence, associativity, lhsOperandType, rhsOperandType, operandTypePreprocessor, resultType, operatorMode, implementation, null);
	}

	private <L, R, RESULT> void registerOperator(String operator, int precedence, Associativity associativity, Class<L> lhsOperandType, Class<R> rhsOperandType, BinaryOperatorOperandTypePreprocessor operandTypePreprocessor, Class<RESULT> resultType, BinaryOperatorMode operatorMode, BiFunction<L, R, RESULT> implementation, Function<L, NullableOptional<RESULT>> shortCircuitImplementation) {
		BinaryOperatorInfo operatorInfo = new BinaryOperatorInfoBuilder<>(operator, precedence, associativity, lhsOperandType, rhsOperandType, operandTypePreprocessor, resultType, implementation)
			.operatorMode(operatorMode)
			.shortCircuitImplementation(shortCircuitImplementation)
			.build();
		register(operatorInfo);
	}

	private <L, R, RESULT> void registerOperator(String operator, int precedence, Associativity associativity, Class<L> lhsOperandType, Class<R> rhsOperandType, BinaryOperatorOperandTypePreprocessor operandTypePreprocessor, BiFunction<Class<? extends L>, Class<? extends R>, Class<? extends RESULT>> resultTypeProvider, BinaryOperatorMode operatorMode, BiFunction<L, R, RESULT> implementation) {
		BinaryOperatorInfo operatorInfo = new BinaryOperatorInfoBuilder<>(operator, precedence, associativity, lhsOperandType, rhsOperandType, operandTypePreprocessor, resultTypeProvider, implementation)
			.operatorMode(operatorMode)
			.build();
		register(operatorInfo);
	}
}
