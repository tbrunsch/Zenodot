package dd.kms.zenodot.impl.settings.operators.unary;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import dd.kms.zenodot.api.common.ReflectionUtils;
import dd.kms.zenodot.api.matching.TypeMatch;
import dd.kms.zenodot.api.settings.operators.OperatorException;
import dd.kms.zenodot.api.settings.operators.unary.UnaryOperatorInfo;
import dd.kms.zenodot.api.settings.operators.unary.UnaryOperatorMode;
import dd.kms.zenodot.api.settings.operators.unary.UnaryOperatorRegistry;
import dd.kms.zenodot.framework.matching.MatchRatings;
import dd.kms.zenodot.framework.wrappers.InfoProvider;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;

public class UnaryOperatorRegistryImpl implements UnaryOperatorRegistry
{
	private final Multimap<String, UnaryOperatorInfo>	operatorInfos;

	public UnaryOperatorRegistryImpl() {
		operatorInfos = ArrayListMultimap.create();
	}

	public UnaryOperatorRegistryImpl(UnaryOperatorRegistry that) {
		operatorInfos = ArrayListMultimap.create();
		Collection<String> operators = that.getOperators();
		for (String operator : operators) {
			Collection<UnaryOperatorInfo> specificOperatorInfos = that.getOperatorInfos(operator);
			for (UnaryOperatorInfo specificOperatorInfo : specificOperatorInfos) {
				operatorInfos.put(operator, specificOperatorInfo);
			}
		}
	}

	@Override
	public Collection<String> getOperators() {
		return operatorInfos.keySet();
	}

	@Override
	public Collection<UnaryOperatorInfo> getOperatorInfos(String operator) {
		return operatorInfos.get(operator);
	}

	@Override
	public UnaryOperatorInfo getBestMatchingOperatorInfo(String operator, Class<?> operandType) throws OperatorException {
		Collection<UnaryOperatorInfo> operatorInfos = getOperatorInfos(operator);

		TypeMatch bestTypeMatch = TypeMatch.NONE;
		List<UnaryOperatorInfo> bestMatchingOperatorInfos = new ArrayList<>();
		for (UnaryOperatorInfo operatorInfo : operatorInfos) {
			Class<?> operandClass = operatorInfo.getOperandClass();
			TypeMatch typeMatch = MatchRatings.rateTypeMatch(operandClass, operandType);
			int comparisonResult = typeMatch.compareTo(bestTypeMatch);
			if (comparisonResult < 0) {
				bestMatchingOperatorInfos.clear();
				bestTypeMatch = typeMatch;
			}
			if (comparisonResult <= 0) {
				bestMatchingOperatorInfos.add(operatorInfo);
			}
		}
		if (bestTypeMatch == TypeMatch.NONE) {
			if (operandType == InfoProvider.NO_TYPE) {
				throw new OperatorException("Unary operator '" + operator + "' cannot be applied to null");
			} else {
				throw new OperatorException("Unary operator '" + operator + "' cannot be applied to instances of type '" + operandType.getSimpleName() + "'");
			}
		}
		if (bestMatchingOperatorInfos.size() > 1) {
			Class<?> operandClass1 = bestMatchingOperatorInfos.get(0).getOperandClass();
			Class<?> operandClass2 = bestMatchingOperatorInfos.get(1).getOperandClass();
			throw new OperatorException("Unary operator '" + operator + "' is ambiguous for type '" + operandType.getSimpleName() + "': Implementations are available for '" + operandClass1.getSimpleName() + "' and '" + operandClass2.getSimpleName() + "'");
		}
		if (bestMatchingOperatorInfos.isEmpty()) {
			throw new IllegalStateException("Internal error: No best unary operator implementation found though there should be");
		}
		return bestMatchingOperatorInfos.get(0);
	}

	@Override
	public <T> UnaryOperatorRegistry register(String operator, Class<T> operandClass, Class<?> resultClass, Function<T, ?> operatorImplementation) {
		return register(operator, operandClass, resultClass, UnaryOperatorMode.RETURN_RESULT, operatorImplementation);
	}

	@Override
	public <T> UnaryOperatorRegistry register(String operator, Class<T> operandClass, Class<?> resultClass, UnaryOperatorMode operatorMode, Function<T, ?> operatorImplementation) {
		Function<Object, Object> wrappedImplementation = o -> operatorImplementation.apply(ReflectionUtils.convertTo(o, operandClass, false));
		UnaryOperatorInfo operatorInfo = new UnaryOperatorInfo(operator, operandClass, resultClass, operatorMode, wrappedImplementation);
		operatorInfos.put(operator, operatorInfo);
		return this;
	}

	@Override
	public UnaryOperatorRegistry registerPrefixOperatorsWithAssignment() {
		registerPrefixOperatorWithAssignment("++", a -> (char) (a + 1), a -> (byte) (a + 1), a -> (short) (a + 1), a -> a + 1, a -> a + 1, a -> a + 1, a -> a + 1);
		registerPrefixOperatorWithAssignment("--", a -> (char) (a - 1), a -> (byte) (a - 1), a -> (short) (a - 1), a -> a - 1, a -> a - 1, a -> a - 1, a -> a - 1);
		return this;
	}

	private void registerPrefixOperatorWithAssignment(String operator, Function<Character, Character> charImpl, Function<Byte, Byte> byteImpl, Function<Short, Short> shortImpl, Function<Integer, Integer> intImpl, Function<Long, Long> longImpl, Function<Float, Float> floatImpl, Function<Double, Double> doubleImpl) {
		registerPrefixOperatorWithAssignment(operator,	char.class,		charImpl);
		registerPrefixOperatorWithAssignment(operator,	byte.class,		byteImpl);
		registerPrefixOperatorWithAssignment(operator,	short.class,	shortImpl);
		registerPrefixOperatorWithAssignment(operator,	int.class,		intImpl);
		registerPrefixOperatorWithAssignment(operator,	long.class,		longImpl);
		registerPrefixOperatorWithAssignment(operator,	float.class,	floatImpl);
		registerPrefixOperatorWithAssignment(operator,	double.class,	doubleImpl);
	}

	private <S> void registerPrefixOperatorWithAssignment(String operator, Class<S> operandClass, Function<S, S> implementation) {
		register(operator, operandClass, operandClass, UnaryOperatorMode.RETURN_RESULT_ASSIGN_RESULT, implementation);
	}

	@Override
	public UnaryOperatorRegistry registerSignOperators() {
		registerSignOperators("+", a -> +a, a -> +a, a -> +a, a -> +a, a -> +a, a -> +a, a -> +a);
		registerSignOperators("-", a -> -a, a -> -a, a -> -a, a -> -a, a -> -a, a -> -a, a -> -a);
		return this;
	}

	private void registerSignOperators(String operator, Function<Character, Integer> charImpl, Function<Byte, Integer> byteImpl, Function<Short, Integer> shortImpl, Function<Integer, Integer> intImpl, Function<Long, Long> longImpl, Function<Float, Float> floatImpl, Function<Double, Double> doubleImpl) {
		registerSignOperator(operator,	char.class,		int.class,		charImpl);
		registerSignOperator(operator,	byte.class,		int.class,		byteImpl);
		registerSignOperator(operator,	short.class,	int.class,		shortImpl);
		registerSignOperator(operator,	int.class,		int.class,		intImpl);
		registerSignOperator(operator,	long.class,		long.class,		longImpl);
		registerSignOperator(operator,	float.class,	float.class,	floatImpl);
		registerSignOperator(operator,	double.class,	double.class,	doubleImpl);
	}

	private <S, T> void registerSignOperator(String operator, Class<S> operandClass, Class<T> resultClass, Function<S, T> implementation) {
		register(operator, operandClass, resultClass, implementation);
	}

	 @Override
	 public UnaryOperatorRegistry registerNegationOperators() {
		register("!", boolean.class, boolean.class, b -> !b);
		register("~", char.class, int.class, i -> ~i);
		register("~", byte.class, int.class, i -> ~i);
		register("~", short.class, int.class, i -> ~i);
		register("~", int.class, int.class, i -> ~i);
		register("~", long.class, long.class, l -> ~l);
		return this;
	}
}
