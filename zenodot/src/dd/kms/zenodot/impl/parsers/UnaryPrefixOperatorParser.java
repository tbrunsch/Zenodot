package dd.kms.zenodot.impl.parsers;

import dd.kms.zenodot.api.ParseException;
import dd.kms.zenodot.api.Variables;
import dd.kms.zenodot.api.debug.LogLevel;
import dd.kms.zenodot.api.settings.operators.OperatorException;
import dd.kms.zenodot.api.settings.operators.unary.UnaryOperatorInfo;
import dd.kms.zenodot.api.settings.operators.unary.UnaryOperatorMode;
import dd.kms.zenodot.api.settings.operators.unary.UnaryOperatorRegistry;
import dd.kms.zenodot.framework.common.ObjectInfoProvider;
import dd.kms.zenodot.framework.flowcontrol.CodeCompletionException;
import dd.kms.zenodot.framework.flowcontrol.EvaluationException;
import dd.kms.zenodot.framework.flowcontrol.InternalErrorException;
import dd.kms.zenodot.framework.flowcontrol.SyntaxException;
import dd.kms.zenodot.framework.parsers.AbstractParser;
import dd.kms.zenodot.framework.parsers.ParserConfidence;
import dd.kms.zenodot.framework.parsers.expectations.ObjectParseResultExpectation;
import dd.kms.zenodot.framework.result.ObjectParseResult;
import dd.kms.zenodot.framework.tokenizer.TokenStream;
import dd.kms.zenodot.framework.utils.ParserToolbox;
import dd.kms.zenodot.framework.wrappers.InfoProvider;
import dd.kms.zenodot.framework.wrappers.ObjectInfo;

import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Parses prefix unary operators applied to an expression in the context of {@code this}. The following
 * expressions can currently be parsed:
 * <ul>
 *     <li>{@code ++<expression>}</li>
 *     <li>{@code --<expression>}</li>
 *     <li>{@code +<expression>}</li>
 *     <li>{@code -<expression>}</li>
 *     <li>{@code !<expression>}</li>
 *     <li>{@code ~<expression>}</li>
 * </ul>
 * Note that the postfix operators {@code <expression>++} and {@code <expression>--} are not supported.
 */
public class UnaryPrefixOperatorParser extends AbstractParser<ObjectInfo, ObjectParseResult, ObjectParseResultExpectation>
{
	private final UnaryOperatorRegistry	registry;
	private final List<String>			sortedOperators;

	public UnaryPrefixOperatorParser(ParserToolbox parserToolbox) {
		super(parserToolbox);
		registry = parserToolbox.getUnaryOperatorRegistry();
		sortedOperators = registry.getOperators().stream()
			.sorted(Comparator.comparing(String::length).reversed())
			.collect(Collectors.toList());
	}

	@Override
	protected ObjectParseResult doParse(TokenStream tokenStream, ObjectInfo contextInfo, ObjectParseResultExpectation expectation) throws SyntaxException, CodeCompletionException, EvaluationException, InternalErrorException {
		String operator = tokenStream.readString(sortedOperators, TokenStream.NO_COMPLETIONS);
		if (operator == null) {
			throw new SyntaxException("Expected an unary prefix operator");
		}

		increaseConfidence(ParserConfidence.RIGHT_PARSER);

		ObjectParseResult expressionParseResult = parserToolbox.createParser(SimpleExpressionParser.class).parse(tokenStream, contextInfo, expectation);
		ObjectInfo expressionInfo = expressionParseResult.getObjectInfo();

		ObjectInfo operatorResult;
		try {
			operatorResult = applyOperator(expressionInfo, operator, parserToolbox.inject(ObjectInfoProvider.class), registry);
			log(LogLevel.SUCCESS, "applied operator successfully");
		} catch (OperatorException e) {
			throw new EvaluationException("Applying operator failed: " + e.getMessage(), e);
		}
		return new UnaryPrefixOperatorParseResult(expressionParseResult, operator, registry, operatorResult, tokenStream);
	}

	private static ObjectInfo applyOperator(ObjectInfo operandInfo, String operator, ObjectInfoProvider objectInfoProvider, UnaryOperatorRegistry registry) throws OperatorException {
		Class<?> operandType = objectInfoProvider.getType(operandInfo);
		UnaryOperatorInfo operatorInfo = registry.getBestMatchingOperatorInfo(operator, operandType);

		ObjectInfo.ValueSetter operandSetter = operandInfo.getValueSetter();
		UnaryOperatorMode operatorMode = operatorInfo.getOperatorMode();

		if (operatorMode.isWithAssignment() && operandSetter == null) {
			throw new OperatorException("Operator \"" + operator + "\" cannot be applied because the operand does not permit assignments");
		}

		Function<Object, Object> operatorImplementation = operatorInfo.getImplementation();
		Object operand = operandInfo.getObject();
		Object operatorResult = objectInfoProvider.isEvaluate() && operand != InfoProvider.INDETERMINATE_VALUE
			? operatorImplementation.apply(operand)
			: InfoProvider.INDETERMINATE_VALUE;
		Class<?> operatorResultClass = operatorInfo.getResultClass();

		final ObjectInfo resultInfo;
		switch (operatorMode) {
			case RETURN_RESULT:
			case RETURN_RESULT_ASSIGN_RESULT: {
				resultInfo = InfoProvider.createObjectInfo(operatorResult, operatorResultClass);
				break;
			}
			case RETURN_OPERAND_ASSIGN_RESULT: {
				resultInfo = InfoProvider.createObjectInfo(operand, operandInfo.getDeclaredType());
				break;
			}
			default:
				throw new IllegalStateException("Unsupported operator mode: " + operatorMode);
		}

		if (operatorMode.isWithAssignment()) {
			// TODO: Check that type of value to assign is assignable to target type
			if (objectInfoProvider.isEvaluateWithSideEffects()) {
				ObjectInfo assignInfo = InfoProvider.createObjectInfo(operatorResult, operatorResultClass, operandSetter);
				operandSetter.setObjectInfo(assignInfo);
			}
		}

		return resultInfo;
	}

	private static class UnaryPrefixOperatorParseResult extends ObjectParseResult
	{
		private final ObjectParseResult 	expressionParseResult;
		private final String				operator;
		private final UnaryOperatorRegistry	registry;

		private UnaryPrefixOperatorParseResult(ObjectParseResult expressionParseResult, String operator, UnaryOperatorRegistry registry, ObjectInfo operatorResult, TokenStream tokenStream) {
			super(operatorResult, tokenStream);
			this.expressionParseResult = expressionParseResult;
			this.operator = operator;
			this.registry = registry;
		}

		@Override
		protected ObjectInfo doEvaluate(ObjectInfo thisInfo, ObjectInfo contextInfo, Variables variables) throws ParseException {
			ObjectInfo expressionInfo = expressionParseResult.evaluate(thisInfo, contextInfo, variables);
			try {
				return applyOperator(expressionInfo, operator, ObjectInfoProvider.DYNAMIC_OBJECT_INFO_PROVIDER, registry);
			} catch (OperatorException e) {
				throw new ParseException(getExpression(), getPosition(), "Exception when evaluating operator '" + operator + "': " + e.getMessage(), e);
			}
		}
	}
}
