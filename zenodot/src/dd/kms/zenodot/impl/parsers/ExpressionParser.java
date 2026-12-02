package dd.kms.zenodot.impl.parsers;

import com.google.common.base.Preconditions;
import com.google.common.collect.Iterables;
import dd.kms.zenodot.api.ParseException;
import dd.kms.zenodot.api.Variables;
import dd.kms.zenodot.api.common.NullableOptional;
import dd.kms.zenodot.api.common.ReflectionUtils;
import dd.kms.zenodot.api.debug.LogLevel;
import dd.kms.zenodot.api.matching.MatchRating;
import dd.kms.zenodot.api.matching.StringMatch;
import dd.kms.zenodot.api.matching.TypeMatch;
import dd.kms.zenodot.api.result.CodeCompletion;
import dd.kms.zenodot.api.settings.EvaluationMode;
import dd.kms.zenodot.api.settings.operators.OperatorException;
import dd.kms.zenodot.api.settings.operators.binary.Associativity;
import dd.kms.zenodot.api.settings.operators.binary.BinaryOperatorInfo;
import dd.kms.zenodot.api.settings.operators.binary.BinaryOperatorMode;
import dd.kms.zenodot.api.settings.operators.binary.BinaryOperatorRegistry;
import dd.kms.zenodot.framework.common.ObjectInfoProvider;
import dd.kms.zenodot.framework.flowcontrol.CodeCompletionException;
import dd.kms.zenodot.framework.flowcontrol.EvaluationException;
import dd.kms.zenodot.framework.flowcontrol.InternalErrorException;
import dd.kms.zenodot.framework.flowcontrol.SyntaxException;
import dd.kms.zenodot.framework.matching.MatchRatings;
import dd.kms.zenodot.framework.parsers.AbstractParser;
import dd.kms.zenodot.framework.parsers.CallerContext;
import dd.kms.zenodot.framework.parsers.ParserConfidence;
import dd.kms.zenodot.framework.parsers.expectations.ObjectParseResultExpectation;
import dd.kms.zenodot.framework.result.ClassParseResult;
import dd.kms.zenodot.framework.result.CodeCompletions;
import dd.kms.zenodot.framework.result.ObjectParseResult;
import dd.kms.zenodot.framework.tokenizer.CompletionInfo;
import dd.kms.zenodot.framework.tokenizer.TokenStream;
import dd.kms.zenodot.framework.utils.ParseUtils;
import dd.kms.zenodot.framework.utils.ParserToolbox;
import dd.kms.zenodot.framework.wrappers.InfoProvider;
import dd.kms.zenodot.framework.wrappers.ObjectInfo;
import dd.kms.zenodot.impl.result.codecompletions.CodeCompletionFactory;
import dd.kms.zenodot.impl.utils.dataproviders.OperatorResultProvider;

import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Parses arbitrary Java expressions including binary operators by using the
 * {@link SimpleExpressionParser} for parsing the operands.
 */
public class ExpressionParser extends AbstractParser<ObjectInfo, ObjectParseResult, ObjectParseResultExpectation>
{
	private static final String	OPERATOR_INSTANCE_OF	= "instanceof ";

	private final BinaryOperatorRegistry	registry;
	private final List<String>				sortedOperators;
	private final int						minOperatorPrecedenceLevelToConsider;

	public ExpressionParser(ParserToolbox parserToolbox, int minOperatorPrecedenceLevelToConsider) {
		super(parserToolbox);
		this.minOperatorPrecedenceLevelToConsider = minOperatorPrecedenceLevelToConsider;

		registry = parserToolbox.getBinaryOperatorRegistry();
		sortedOperators = registry.getOperators().stream()
			.sorted(Comparator.comparing(String::length).reversed())
			.collect(Collectors.toList());
	}

	@Override
	protected ObjectParseResult doParse(TokenStream tokenStream, ObjectInfo contextInfo, ObjectParseResultExpectation expectation) throws CodeCompletionException, SyntaxException, EvaluationException, InternalErrorException {
		ObjectParseResultExpectation operandExpectation = expectation.parseWholeText(false).resultTypeMustMatch(false);

		List<ObjectParseResult> operands = new ArrayList<>();
		List<BinaryOperatorInfo> operators = new ArrayList<>();

		log(LogLevel.INFO, "parsing first operand");
		SimpleExpressionParser simpleExpressionParser = parserToolbox.createParser(SimpleExpressionParser.class);
		CallerContext callerContext = getCallerContext();
		/*
		 * Apply the caller context only to the first operand and not to further operands.
		 * This covers the most important use cases for evaluators of this context. Additionally,
		 * handling the caller context when parsing further operands would be much more complicated.
		 */
		simpleExpressionParser.setCallerContext(callerContext);
		ObjectParseResult firstOperand = simpleExpressionParser.parse(tokenStream, contextInfo, operandExpectation);
		ObjectInfo accumulatedResultInfo = firstOperand.getObjectInfo();
		operands.add(firstOperand);

		increaseConfidence(ParserConfidence.RIGHT_PARSER);

		/*
		 * If short circuit evaluation becomes active, then we must switch to a non-evaluating contextInfo,
		 * but still check for syntax errors.
		 */
		ParserToolbox parserToolbox = this.parserToolbox;
		boolean considerOperatorResult = true;
		ObjectInfoProvider objectInfoProvider = parserToolbox.inject(ObjectInfoProvider.class);
		while (true) {
			int posBeforeOperator = tokenStream.getPosition();

			String operator = tokenStream.readString(sortedOperators, TokenStream.NO_COMPLETIONS);
			int precedence = Integer.MIN_VALUE;
			if (operator == null) {
				operator = tokenStream.readString(Collections.singletonList(OPERATOR_INSTANCE_OF), this::completeInstanceOfOperator);
				if (operator != null) {
					// Hack: The instanceof operator has the same precedence as "<"
					precedence = registry.getPrecedence("<");
				}
			} else {
				precedence = registry.getPrecedence(operator);
			}

			if (operator == null || precedence < minOperatorPrecedenceLevelToConsider) {
				// Example: parsed "+" in "a*b + c" => only evaluate "a*b" and let outer expression parser evaluate sum of a*b and c
				tokenStream.setPosition(posBeforeOperator);
				return operators.isEmpty()
						? Iterables.getOnlyElement(operands)
						: new ExpressionParseResult(operands, operators, accumulatedResultInfo, tokenStream, registry);
			}
			log(LogLevel.SUCCESS, "detected binary operator '" + operator + "' at " + tokenStream);

			if (OPERATOR_INSTANCE_OF.equals(operator)) {
				ExpressionParseResult expressionParseResult = new ExpressionParseResult(operands, operators, accumulatedResultInfo, tokenStream, registry);
				ClassParseResult classParseResult = ParseUtils.parseClass(tokenStream, parserToolbox);
				Class<?> type = classParseResult.getType();
				OperatorResultProvider operatorResultProvider = parserToolbox.inject(OperatorResultProvider.class);
				ObjectInfo instanceOfInfo;
				try {
					instanceOfInfo = operatorResultProvider.getInstanceOfInfo(expressionParseResult.getObjectInfo(), type);
				} catch (OperatorException e) {
					log(LogLevel.ERROR, "applying operator failed: " + e.getMessage());
					throw new SyntaxException(e.getMessage());
				}
				InstanceOfParseResult instanceOfParseResult = new InstanceOfParseResult(expressionParseResult, type, instanceOfInfo, tokenStream);
				if (considerOperatorResult) {
					accumulatedResultInfo = instanceOfParseResult.getObjectInfo();
				}

				operands = new ArrayList<>();
				operators = new ArrayList<>();
				operands.add(instanceOfParseResult);
				continue;
			}

			/*
			 * We use an expression parser to parse the next operand. This can also be a compound expression,
			 * so we use the expression parser and must specify an operator precedence level.
			 *
			 * Case 1: left-to-right associative operator: The next operator must only contain operators
			 * of higher precedence (= lower precedence level). Example: Parsed "+" in "a + b*c + d". Now
			 * use the expression parser for evaluating b*c as second operand. Operators with the same
			 * precedence level as "+" or higher are not allowed.
			 *
			 * Case 2: right-to-left associative operator: The next operator must only contain operators
			 * of higher or the same precedence. Example: Parsed first "=" in "a = b = c*d". Now use the
			 * expression parser for evaluating "b = c*d" as second operand.
			 */
			Associativity associativity = registry.getAssociativity(operator);
			int operatorPrecedenceLevelForNextOperand = precedence + (associativity == Associativity.LEFT_TO_RIGHT ? 1 : 0);

			if (considerOperatorResult && stopCircuitEvaluation(accumulatedResultInfo, operator, registry)) {
				parserToolbox = parserToolbox.withEvaluationMode(EvaluationMode.MIXED);
				considerOperatorResult = false;
			}
			log(LogLevel.INFO, "parsing next operand");
			AbstractParser<ObjectInfo, ObjectParseResult, ObjectParseResultExpectation> nextOperandParser = parserToolbox.createExpressionParser(operatorPrecedenceLevelForNextOperand);
			ObjectParseResult nextOperand = nextOperandParser.parse(tokenStream, contextInfo, operandExpectation);
			ObjectInfo nextOperandInfo = nextOperand.getObjectInfo();
			operands.add(nextOperand);
			try {
				BinaryOperatorInfo operatorInfo = determineOperatorImplementation(accumulatedResultInfo, nextOperandInfo, operator, registry);
				operators.add(operatorInfo);

				// Check syntax even if result of operator is not considered because of short circuit evaluation
				ObjectInfo operatorResult = applyOperator(objectInfoProvider, accumulatedResultInfo, nextOperandInfo, operatorInfo, registry);
				if (considerOperatorResult) {
					accumulatedResultInfo = operatorResult;
				}
				log(LogLevel.SUCCESS, "applied operator successfully");
			} catch (OperatorException e) {
				log(LogLevel.ERROR, "applying operator failed: " + e.getMessage());
				throw new SyntaxException(e.getMessage());
			} catch (Throwable t) {
				StringBuilder builder = new StringBuilder("applying operator '" + operator + "' failed: ");
				String error = ParseUtils.formatException(t, builder).toString();
				log(LogLevel.ERROR, error);
				throw new SyntaxException(error, t);
			}
		}
	}

	private CodeCompletions completeInstanceOfOperator(CompletionInfo info) {
		int insertionBegin = getInsertionBegin(info);
		int insertionEnd = getInsertionEnd(info);
		String nameToComplete = getTextToComplete(info);

		if (OPERATOR_INSTANCE_OF.startsWith(nameToComplete)) {
			MatchRating matchRating = MatchRatings.create(StringMatch.PREFIX, TypeMatch.NONE, false);
			CodeCompletion codeCompletion = CodeCompletionFactory.keywordCompletion(OPERATOR_INSTANCE_OF, insertionBegin, insertionEnd, matchRating);
			return CodeCompletions.of(codeCompletion);
		}
		return CodeCompletions.NONE;
	}

	private static BinaryOperatorInfo determineOperatorImplementation(ObjectInfo lhsOperandInfo, ObjectInfo rhsOperandInfo, String operator, BinaryOperatorRegistry registry) throws OperatorException {
		/**
		 * We use declared types rather than runtime types. This has the following consequences:
		 *
		 * (1) o1 + o2 leads to an error if o1 and o2 are declared as Object, but whose runtime types are Integer and Integer
		 * (2) o1 == o2 can be evaluated if o1 and o2 are declared as Object, but whose runtime types are ArrayList and HashSet
		 *
		 * If we used runtime types instead, then for both the opposite would be the case. We consider getting an error for "o1 == o2"
		 * worse than getting an error for "o1 + o2".
		 */
		Class<?> declaredLhsOperandType = lhsOperandInfo.getDeclaredType();
		Class<?> declaredRhsOperandType = rhsOperandInfo.getDeclaredType();
		return registry.getBestMatchingOperatorInfo(operator, declaredLhsOperandType, declaredRhsOperandType);
	}

	private static ObjectInfo applyOperator(ObjectInfoProvider objectInfoProvider, ObjectInfo lhsOperandInfo, ObjectInfo rhsOperandInfo, BinaryOperatorInfo operatorInfo, BinaryOperatorRegistry registry) throws OperatorException {
		BinaryOperatorMode operatorMode = operatorInfo.getOperatorMode();

		String targetOperandSide = null;
		ObjectInfo targetOperandInfo = null;
		if (operatorMode.isWithAssignmentLeft()) {
			targetOperandSide = "left";
			targetOperandInfo = lhsOperandInfo;
		} else if (operatorMode.isWithAssignmentRight()) {
			targetOperandSide = "right";
			targetOperandInfo = rhsOperandInfo;
		}

		ObjectInfo.ValueSetter targetOperandSetter = null;
		if (targetOperandInfo != null) {
			targetOperandSetter = targetOperandInfo.getValueSetter();
			if (targetOperandSetter == null) {
				throw new OperatorException("Operator \"" + operatorInfo.getOperator() + "\" cannot be applied because the " + targetOperandSide + " operand does not permit assignments");
			}
		}

		Object lhsOperand = lhsOperandInfo.getObject();
		Object rhsOperand = rhsOperandInfo.getObject();

		Function<Object, NullableOptional<?>> shortCircuitImplementation = operatorInfo.getShortCircuitImplementation();
		NullableOptional<?> shortCircuitValue = shortCircuitImplementation != null && lhsOperand != InfoProvider.INDETERMINATE_VALUE
			? shortCircuitImplementation.apply(lhsOperand)
			: NullableOptional.empty();
		Object operatorResult;
		if (shortCircuitValue.isPresent()) {
			operatorResult = shortCircuitValue.get();
		} else {
			BiFunction<Object, Object, Object> operatorImplementation = operatorInfo.getImplementation();
			try {
				operatorResult = objectInfoProvider.isEvaluate() && lhsOperand != InfoProvider.INDETERMINATE_VALUE && rhsOperand != InfoProvider.INDETERMINATE_VALUE
					? operatorImplementation.apply(lhsOperand, rhsOperand)
					: InfoProvider.INDETERMINATE_VALUE;
			} catch (RuntimeException e) {
				throw new OperatorException("Error executing operator \"" + operatorInfo.getOperator() + "\": " + e.getMessage(), e);
			}
		}

		BiFunction<Class<?>, Class<?>, Class<?>> resultTypeProvider = operatorInfo.getResultTypeProvider();

		/*
		 * The result type of the operator implementation, not of the whole operator.
		 * For the assignment operator this is a difference:
		 *   - result type: type of RHS
		 *   - operator's result type: type of LHS
		 */
		Class<?> declaredLhsOperandType = lhsOperandInfo.getDeclaredType();
		Class<?> declaredRhsOperandType = rhsOperandInfo.getDeclaredType();
		Class<?> resultType = resultTypeProvider.apply(declaredLhsOperandType, declaredRhsOperandType);

		final ObjectInfo resultInfo;
		switch (operatorMode) {
			case RETURN_RESULT: {
				resultInfo = InfoProvider.createObjectInfo(operatorResult, resultType);
				break;
			}
			case RETURN_RESULT_ASSIGN_RESULT_LEFT: {
				// e.g. assignment operator: result type = RHS type, but operator result type = LHS type
				if (operatorResult != InfoProvider.INDETERMINATE_VALUE && operatorResult != null) {
					try {
						operatorResult = ReflectionUtils.convertTo(operatorResult, declaredLhsOperandType, true);
					} catch (ClassCastException e) {
						throw new OperatorException("Instance of type '" + operatorResult.getClass().getName() + "' cannot be assigned to declared type '" + declaredLhsOperandType.getName() + "'");
					}
				}
				resultInfo = InfoProvider.createObjectInfo(operatorResult, declaredLhsOperandType);
				break;
			}
			case RETURN_RESULT_ASSIGN_RESULT_RIGHT: {
				// analogy to assignment operator: operator result type = RHS type
				if (operatorResult != InfoProvider.INDETERMINATE_VALUE && operatorResult != null) {
					try {
						operatorResult = ReflectionUtils.convertTo(operatorResult, declaredRhsOperandType, true);
					} catch (ClassCastException e) {
						throw new OperatorException("Instance of type '" + operatorResult.getClass().getName() + "' cannot be assigned to declared type '" + declaredRhsOperandType.getName() + "'");
					}
				}
				resultInfo = InfoProvider.createObjectInfo(operatorResult, declaredRhsOperandType);
				break;
			}
			case RETURN_LEFT_OPERAND_ASSIGN_RESULT_LEFT: {
				resultInfo = InfoProvider.createObjectInfo(lhsOperand, declaredLhsOperandType);
				break;
			}
			case RETURN_RIGHT_OPERAND_ASSIGN_RESULT_RIGHT: {
				resultInfo = InfoProvider.createObjectInfo(rhsOperand, declaredRhsOperandType);
				break;
			}
			default:
				throw new IllegalStateException("Unsupported operator mode: " + operatorMode);
		}

		if (targetOperandInfo != null) {
			ObjectInfo assignInfo = InfoProvider.createObjectInfo(operatorResult, resultType, targetOperandSetter);
			Class<?> sourceType = objectInfoProvider.getType(assignInfo);

			Class<?> declaredTargetType = targetOperandInfo.getDeclaredType();
			TypeMatch typeMatch = MatchRatings.rateTypeMatch(declaredTargetType, sourceType);
			if (typeMatch == TypeMatch.NONE) {
				throw new OperatorException("Instance of type '" + sourceType.getName() + "' cannot be assigned to declared type '" + declaredTargetType.getName() + "'");
			}

			if (objectInfoProvider.isEvaluateWithSideEffects()) {
				try {
					targetOperandSetter.setObjectInfo(assignInfo);
				} catch (IllegalArgumentException e) {
					throw new OperatorException("Assignment failed: " + e.getMessage(), e);
				}
			}
		}

		return resultInfo;
	}

	private static boolean stopCircuitEvaluation(ObjectInfo lhsOperandInfo, String operator, BinaryOperatorRegistry registry) throws InternalErrorException {
		Object lhsOperand = lhsOperandInfo.getObject();
		Boolean totalApplyShortCircuitEvaluation = null;
		Collection<BinaryOperatorInfo> operatorInfos = registry.getOperatorInfos(operator);
		for (BinaryOperatorInfo operatorInfo : operatorInfos) {
			boolean applyShortCircuitEvaluation = isApplyShortCircuitEvaluation(lhsOperand, operatorInfo);
			if (totalApplyShortCircuitEvaluation != null && applyShortCircuitEvaluation != totalApplyShortCircuitEvaluation) {
				throw new InternalErrorException("Different implementations of operator '" + operatorInfo.getOperator() + "' dictate a different behavior regarding short circuit evaluation");
			}
			totalApplyShortCircuitEvaluation = applyShortCircuitEvaluation;
		}
		return Boolean.TRUE.equals(totalApplyShortCircuitEvaluation);
	}

	private static boolean isApplyShortCircuitEvaluation(Object lhsOperand, BinaryOperatorInfo operatorInfo) {
		if (lhsOperand == InfoProvider.INDETERMINATE_VALUE) {
			return false;
		}
		Function<Object, NullableOptional<?>> shortCircuitImplementation = operatorInfo.getShortCircuitImplementation();
		if (shortCircuitImplementation == null) {
			return false;
		}
		NullableOptional<?> shortCircuitResultValue = shortCircuitImplementation.apply(lhsOperand);
		return shortCircuitResultValue.isPresent();
	}

	private static class ExpressionParseResult extends ObjectParseResult
	{
		private final List<ObjectParseResult>	operands;
		private final List<BinaryOperatorInfo>	operators;
		private final BinaryOperatorRegistry	registry;

		ExpressionParseResult(List<ObjectParseResult> operands, List<BinaryOperatorInfo> operators, ObjectInfo expressionInfo, TokenStream tokenStream, BinaryOperatorRegistry registry) {
			super(expressionInfo, tokenStream);

			Preconditions.checkArgument(operands.size() == operators.size() + 1);

			/*
			 * Since only the assignment operator evaluates from right to left and has the highest
			 * precedence level (= lowest precedence), it is guaranteed (except for possible coding
			 * bugs) that this constructor is only called for 1 operator if it is right-to-left
			 * associative.
			 */
			boolean canBeEvaluatedFromLeftToRight = operators.size() == 1
				|| operators.stream().allMatch(op -> op.getAssociativity() == Associativity.LEFT_TO_RIGHT);
			Preconditions.checkArgument(canBeEvaluatedFromLeftToRight);

			this.operands = operands;
			this.operators = operators;
			this.registry = registry;
		}

		@Override
		protected ObjectInfo doEvaluate(ObjectInfo thisInfo, ObjectInfo contextInfo, Variables variables) throws ParseException {
			// evaluate from left to right
			ObjectInfo accumulatedResultInfo = operands.get(0).evaluate(thisInfo, contextInfo, variables);
			for (int i = 0; i < operators.size(); i++) {
				BinaryOperatorInfo operator = operators.get(i);
				ObjectParseResult nextOperand = operands.get(i + 1);
				if (isApplyShortCircuitEvaluation(accumulatedResultInfo.getObject(), operator)) {
					return accumulatedResultInfo;
				}
				ObjectInfo nextOperandInfo = nextOperand.evaluate(thisInfo, contextInfo, variables);
				try {
					accumulatedResultInfo = applyOperator(ObjectInfoProvider.DYNAMIC_OBJECT_INFO_PROVIDER, accumulatedResultInfo, nextOperandInfo, operator, registry);
				} catch (OperatorException e) {
					throw new ParseException(getExpression(), nextOperand.getPosition(), "Exception when evaluating operator '" + operator + "': " + e.getMessage(), e);
				}
			}
			return accumulatedResultInfo;
		}
	}

	private static class InstanceOfParseResult extends ObjectParseResult
	{
		private final ExpressionParseResult	expressionParseResult;
		private final Class<?>				type;

		InstanceOfParseResult(ExpressionParseResult expressionParseResult, Class<?> type, ObjectInfo instanceOfInfo, TokenStream tokenStream) {
			super(instanceOfInfo, tokenStream);
			this.expressionParseResult = expressionParseResult;
			this.type = type;
		}

		@Override
		protected ObjectInfo doEvaluate(ObjectInfo thisInfo, ObjectInfo context, Variables variables) throws Exception {
			ObjectInfo objectInfo = expressionParseResult.evaluate(thisInfo, context, variables);
			return OperatorResultProvider.DYNAMIC_OPERATOR_RESULT_PROVIDER.getInstanceOfInfo(objectInfo, type);
		}
	}
}
