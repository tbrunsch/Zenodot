package dd.kms.zenodot.v2.core;

import dd.kms.zenodot.v2.core.eval.EvaluationException;
import dd.kms.zenodot.v2.core.eval.Evaluator;
import dd.kms.zenodot.v2.core.eval.Scope;
import dd.kms.zenodot.v2.core.grammar.Grammar;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.nodes.SequenceNode;
import dd.kms.zenodot.v2.core.operators.BinaryOperationNode;
import dd.kms.zenodot.v2.core.operators.NumericOperations;
import dd.kms.zenodot.v2.core.operators.OperatorParselets;
import dd.kms.zenodot.v2.core.operators.UnaryOperationNode;
import dd.kms.zenodot.v2.core.parselets.*;
import dd.kms.zenodot.v2.core.parser.ParseResult;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.StandardTokens;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A small DSL built from the generic parts of the core: variables, {@code + - * /}, {@code <}, assignments
 * and {@code if(c;e1;e2)}. It shows that a DSL needs no Java-specific code.
 */
class CalculatorDslTest
{
	private static final Grammar	GRAMMAR	= Grammar.builder()
		.trivia(StandardTokens.whitespace())
		.tokens(StandardTokens.identifiers(), StandardTokens.decimalNumbers())
		.prefix(StandardTokens.DECIMAL_NUMBER, Parselets.literal(Double::parseDouble))
		.prefix(StandardTokens.IDENTIFIER, Parselets.name())
		.prefix("(", Parselets.parentheses(")"))
		.prefix("-", OperatorParselets.prefix(30))
		.prefix("if", Parselets.call("(", ";", ")"))
		.infix("=", 1, OperatorParselets.binaryRightAssociative())
		.infix("<", 5, OperatorParselets.binary())
		.infix("+", 10, OperatorParselets.binary())
		.infix("-", 10, OperatorParselets.binary())
		.infix("*", 20, OperatorParselets.binary())
		.infix("/", 20, OperatorParselets.binary())
		.defaultStatement(Parselets.expressionStatement(";"))
		.build();

	private static final Evaluator<Scope<Object>>	EVALUATOR	= Evaluator.<Scope<Object>>builder()
		.on(LiteralNode.class, (node, scope, evaluator) -> node.getValue())
		.on(NameNode.class, (node, scope, evaluator) -> {
			Object value = scope.lookup(node.getName());
			if (value == null) {
				throw new EvaluationException(node, "Unknown variable '" + node.getName() + "'");
			}
			return value;
		})
		.on(ParenthesizedNode.class, (node, scope, evaluator) -> evaluator.evaluate(node.getExpression(), scope))
		.on(UnaryOperationNode.class, (node, scope, evaluator) -> NumericOperations.unary(node.getOperator(), evaluator.evaluate(node.getOperand(), scope)))
		.on(BinaryOperationNode.class, CalculatorDslTest::evaluateBinaryOperation)
		.on(CallNode.class, CalculatorDslTest::evaluateIf)
		.on(ExpressionStatementNode.class, (node, scope, evaluator) -> evaluator.evaluate(node.getExpression(), scope))
		.on(SequenceNode.class, (node, scope, evaluator) -> {
			Object result = null;
			for (Node statement : node.getStatements()) {
				result = evaluator.evaluate(statement, scope);
			}
			return result;
		})
		.build();

	private static Object evaluateBinaryOperation(BinaryOperationNode node, Scope<Object> scope, Evaluator<Scope<Object>> evaluator) throws EvaluationException {
		String operator = node.getOperator();
		if (operator.equals("=")) {
			if (!(node.getLeft() instanceof NameNode)) {
				throw new EvaluationException(node.getLeft(), "Variable expected");
			}
			String name = ((NameNode) node.getLeft()).getName();
			Object value = evaluator.evaluate(node.getRight(), scope);
			if (scope.lookup(name) == null) {
				scope.declare(name, value);
			} else {
				scope.update(name, value);
			}
			return value;
		}
		Object left = evaluator.evaluate(node.getLeft(), scope);
		Object right = evaluator.evaluate(node.getRight(), scope);
		return operator.equals("<")
			? NumericOperations.compare(operator, left, right)
			: NumericOperations.arithmetic(operator, left, right);
	}

	private static Object evaluateIf(CallNode node, Scope<Object> scope, Evaluator<Scope<Object>> evaluator) throws EvaluationException {
		if (node.getArguments().size() != 3) {
			throw new EvaluationException(node, "if requires 3 arguments");
		}
		Object condition = evaluator.evaluate(node.getArguments().get(0), scope);
		if (!(condition instanceof Boolean)) {
			throw new EvaluationException(node.getArguments().get(0), "Condition expected");
		}
		Node branch = node.getArguments().get((Boolean) condition ? 1 : 2);
		return evaluator.evaluate(branch, scope);
	}

	@Test
	void testPrecedenceAndAssociativity() throws EvaluationException {
		assertEquals(7.0, evaluateExpression("1 + 2 * 3"));
		assertEquals(-4.0, evaluateExpression("1 - 2 - 3"));
		assertEquals(9.0, evaluateExpression("(1 + 2) * 3"));
		assertEquals(-6.0, evaluateExpression("-2 * 3"));
		assertEquals(2.0, evaluateExpression("8 / 2 / 2"));
	}

	@Test
	void testIf() throws EvaluationException {
		assertEquals(10.0, evaluateExpression("if(1 < 2; 10; 20)"));
		assertEquals(20.0, evaluateExpression("if(2 < 1; 10; 20)"));
		// "iffy" is an identifier and not the keyword "if"
		Scope<Object> scope = new Scope<>();
		scope.declare("iffy", 3.0);
		assertEquals(4.0, evaluate(Parser.parseExpression(GRAMMAR, "iffy + 1"), scope));
	}

	@Test
	void testStatementsAndVariables() throws EvaluationException {
		ParseResult parseResult = Parser.parseStatements(GRAMMAR, "x = 2; y = x * 3; if(x < y; y - x; x - y);");
		assertFalse(parseResult.hasSyntaxErrors(), () -> parseResult.getSyntaxErrors().toString());
		assertEquals(4.0, evaluate(parseResult, new Scope<>()));

		ParseResult chainedAssignment = Parser.parseStatements(GRAMMAR, "a = b = 5; a + b;");
		assertEquals(10.0, evaluate(chainedAssignment, new Scope<>()));
	}

	@Test
	void testEvaluationError() {
		ParseResult parseResult = Parser.parseExpression(GRAMMAR, "1 + unknown");
		EvaluationException e = assertThrows(EvaluationException.class, () -> evaluate(parseResult, new Scope<>()));
		assertEquals(4, e.getNode().getStart());
	}

	private static Object evaluateExpression(String expression) throws EvaluationException {
		ParseResult parseResult = Parser.parseExpression(GRAMMAR, expression);
		assertFalse(parseResult.hasSyntaxErrors(), () -> parseResult.getSyntaxErrors().toString());
		return evaluate(parseResult, new Scope<>());
	}

	private static Object evaluate(ParseResult parseResult, Scope<Object> scope) throws EvaluationException {
		return EVALUATOR.evaluate(parseResult.getRoot(), scope);
	}
}
