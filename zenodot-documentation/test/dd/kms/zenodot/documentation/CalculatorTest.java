package dd.kms.zenodot.documentation;

import dd.kms.zenodot.v2.core.eval.EvaluationException;
import dd.kms.zenodot.v2.core.eval.Evaluator;
import dd.kms.zenodot.v2.core.eval.Scope;
import dd.kms.zenodot.v2.core.grammar.Grammar;
import dd.kms.zenodot.v2.core.nodes.Nodes;
import dd.kms.zenodot.v2.core.operators.BinaryOperationNode;
import dd.kms.zenodot.v2.core.operators.NumericOperations;
import dd.kms.zenodot.v2.core.operators.OperatorParselets;
import dd.kms.zenodot.v2.core.parselets.LiteralNode;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.core.parselets.Parselets;
import dd.kms.zenodot.v2.core.parser.ParseResult;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.StandardTokens;
import dd.kms.zenodot.v2.core.tokens.TokenRules;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The calculator of {@code docs/Introduction.md}, which only needs the core
 */
public class CalculatorTest
{
	private final Grammar					grammar		= Grammar.builder()
		.trivia(TokenRules.whitespace())
		.tokens(StandardTokens.decimalNumbers(), StandardTokens.identifiers())
		.prefix(StandardTokens.DECIMAL_NUMBER, Parselets.literal(Double::parseDouble))
		.prefix(StandardTokens.IDENTIFIER, Parselets.name())
		.infix("+", 10, OperatorParselets.binary())
		.infix("*", 20, OperatorParselets.binary())
		.build();

	private final Evaluator<Scope<Object>>	evaluator	= Evaluator.<Scope<Object>>builder()
		.on(LiteralNode.class, (node, scope, run) -> node.getValue())
		.on(NameNode.class, (node, scope, run) -> {
			if (!scope.isDeclared(node.getName())) {
				throw new EvaluationException(node, "Unknown variable '" + node.getName() + "'");
			}
			return scope.lookup(node.getName());
		})
		.on(BinaryOperationNode.class, (node, scope, run) -> NumericOperations.arithmetic(node.getOperator(),
			run.evaluate(node.getLeft(), scope), run.evaluate(node.getRight(), scope)))
		.build();

	private final Scope<Object>				variables	= new Scope<>();

	public CalculatorTest() {
		variables.declare("x", 3.0);
	}

	@Test
	public void testErrors() {
		EvaluationException e = assertThrows(EvaluationException.class, () -> evaluator.evaluate(Parser.parseExpression(grammar, "1 + y"), variables));
		assertEquals("Unknown variable 'y'", e.getMessage());
		assertEquals(4, e.getNode().getStart());

		ParseResult parseResult = Parser.parseExpression(grammar, "1 + 2 3");
		assertTrue(parseResult.hasSyntaxErrors());
		assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(parseResult, variables));
	}

	@Test
	public void testCalculator() throws EvaluationException {
		String text = "1 + 2 * x";
		ParseResult parseResult = Parser.parseExpression(grammar, text);
		assertEquals(7.0, evaluator.evaluate(parseResult, variables));
		assertEquals(String.join("\n",
			"BinaryOperationNode '1 + 2 * x'",
			"  LiteralNode '1'",
			"  BinaryOperationNode '2 * x'",
			"    LiteralNode '2'",
			"    NameNode 'x'"), Nodes.describe(parseResult.getRoot(), text).trim());
	}
}
