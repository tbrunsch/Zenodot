package dd.kms.zenodot.v2.core;

import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.access.AccessTarget;
import dd.kms.zenodot.v2.core.access.AccessTargets;
import dd.kms.zenodot.v2.core.access.TagFile;
import dd.kms.zenodot.v2.core.access.TagFileException;
import dd.kms.zenodot.v2.core.access.Tags;
import dd.kms.zenodot.v2.core.eval.AbortReason;
import dd.kms.zenodot.v2.core.eval.EvaluationException;
import dd.kms.zenodot.v2.core.eval.EvaluationRun;
import dd.kms.zenodot.v2.core.eval.Evaluator;
import dd.kms.zenodot.v2.core.eval.ExecutionAbortedError;
import dd.kms.zenodot.v2.core.eval.RunGuard;
import dd.kms.zenodot.v2.core.eval.Scope;
import dd.kms.zenodot.v2.core.grammar.Grammar;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.nodes.SequenceNode;
import dd.kms.zenodot.v2.core.operators.BinaryOperationNode;
import dd.kms.zenodot.v2.core.operators.NumericOperations;
import dd.kms.zenodot.v2.core.operators.OperatorParselets;
import dd.kms.zenodot.v2.core.operators.UnaryOperationNode;
import dd.kms.zenodot.v2.core.parselets.*;
import dd.kms.zenodot.v2.core.parser.Diagnostics;
import dd.kms.zenodot.v2.core.parser.ParseResult;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.StandardTokens;
import dd.kms.zenodot.v2.core.tokens.Token;
import dd.kms.zenodot.v2.core.tokens.TokenRules;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A small DSL built from the generic parts of the core: variables, {@code + - * /}, {@code <}, assignments,
 * {@code if(c;e1;e2)} and the function {@code sqrt(x)}. It shows that a DSL needs no Java-specific code, and how it
 * uses a timeout and access listeners.
 */
class CalculatorDslTest
{
	private static final Grammar	GRAMMAR	= Grammar.builder()
		.trivia(TokenRules.whitespace())
		.tokens(StandardTokens.identifiers(), StandardTokens.decimalNumbers())
		.prefix(StandardTokens.DECIMAL_NUMBER, Parselets.literal(Double::parseDouble))
		.prefix(StandardTokens.IDENTIFIER, Parselets.name())
		.prefix("(", Parselets.parentheses(")"))
		.prefix("-", OperatorParselets.prefix(30))
		.prefix("if", CalculatorDslTest::parseIf)
		.infix("(", 50, Parselets.call(",", ")"))
		.infix("=", 1, OperatorParselets.binaryRightAssociative())
		.infix("<", 5, OperatorParselets.binary())
		.infix("+", 10, OperatorParselets.binary())
		.infix("-", 10, OperatorParselets.binary())
		.infix("*", 20, OperatorParselets.binary())
		.infix("/", 20, OperatorParselets.binary())
		.defaultStatement(Parselets.expressionStatement(";"))
		.build();

	private static Node parseIf(Parser parser, Token token) {
		parser.expect("(");
		List<Node> arguments = Parselets.parseList(parser, ";", ")");
		NameNode callee = new NameNode(token.getStart(), token.getEnd(), token.getText());
		return new CallNode(token.getStart(), parser.getPosition(), callee, arguments);
	}

	private static final Evaluator<Scope<Object>>	EVALUATOR	= evaluatorBuilder().build();

	private static Evaluator.Builder<Scope<Object>> evaluatorBuilder() {
		return Evaluator.<Scope<Object>>builder()
			.on(LiteralNode.class, (node, scope, run) -> node.getValue())
			.on(NameNode.class, (node, scope, run) -> {
				if (!scope.isDeclared(node.getName())) {
					throw new EvaluationException(node, "Unknown variable '" + node.getName() + "'");
				}
				return scope.lookup(node.getName());
			})
			.on(ParenthesizedNode.class, (node, scope, run) -> run.evaluate(node.getExpression(), scope))
			.on(UnaryOperationNode.class, (node, scope, run) -> NumericOperations.unary(node.getOperator(), run.evaluate(node.getOperand(), scope)))
			.on(BinaryOperationNode.class, CalculatorDslTest::evaluateBinaryOperation)
			.on(CallNode.class, CalculatorDslTest::evaluateCall)
			.on(ExpressionStatementNode.class, (node, scope, run) -> run.evaluate(node.getExpression(), scope))
			.on(SequenceNode.class, (node, scope, run) -> {
				Object result = null;
				for (Node statement : node.getStatements()) {
					result = run.evaluate(statement, scope);
				}
				return result;
			});
	}

	private static Object evaluateBinaryOperation(BinaryOperationNode node, Scope<Object> scope, EvaluationRun<Scope<Object>> run) throws EvaluationException {
		String operator = node.getOperator();
		if (operator.equals("=")) {
			if (!(node.getLeft() instanceof NameNode)) {
				throw new EvaluationException(node.getLeft(), "Variable expected");
			}
			String name = ((NameNode) node.getLeft()).getName();
			Object value = run.evaluate(node.getRight(), scope);
			if (scope.isDeclared(name)) {
				scope.update(name, value);
			} else {
				scope.declare(name, value);
			}
			return value;
		}
		Object left = run.evaluate(node.getLeft(), scope);
		Object right = run.evaluate(node.getRight(), scope);
		return operator.equals("<")
			? NumericOperations.compare(operator, left, right)
			: NumericOperations.arithmetic(operator, left, right);
	}

	/**
	 * {@code if(c;e1;e2)} or a function call. The function is an access the host may block.
	 */
	private static Object evaluateCall(CallNode node, Scope<Object> scope, EvaluationRun<Scope<Object>> run) throws EvaluationException {
		Node callee = node.getCallee();
		String name = callee instanceof NameNode ? ((NameNode) callee).getName() : null;
		if ("if".equals(name)) {
			return evaluateIf(node, scope, run);
		}
		if (!"sqrt".equals(name)) {
			throw new EvaluationException(callee, "Unknown function");
		}
		if (node.getArguments().size() != 1) {
			throw new EvaluationException(node, "sqrt requires 1 argument");
		}
		Object argument = run.evaluate(node.getArguments().get(0), scope);
		run.beforeAccess(callee, node, name, AccessKind.CALL, null, new Object[]{ argument });
		return Math.sqrt(((Number) argument).doubleValue());
	}

	private static Object evaluateIf(CallNode node, Scope<Object> scope, EvaluationRun<Scope<Object>> run) throws EvaluationException {
		if (node.getArguments().size() != 3) {
			throw new EvaluationException(node, "if requires 3 arguments");
		}
		Object condition = run.evaluate(node.getArguments().get(0), scope);
		if (!(condition instanceof Boolean)) {
			throw new EvaluationException(node.getArguments().get(0), "Condition expected");
		}
		Node branch = node.getArguments().get((Boolean) condition ? 1 : 2);
		return run.evaluate(branch, scope);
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
	void testFunctionCall() throws EvaluationException {
		assertEquals(5.0, evaluateExpression("sqrt(16) + 1"));
		assertEquals(3.0, evaluateExpression("if(sqrt(4) < 3; 3; 4)"));
	}

	/**
	 * Many syntax errors leave no error node in the tree, so the evaluation would not notice them
	 */
	@Test
	void testTextWithSyntaxErrorsIsNotEvaluated() {
		for (String text : new String[]{ "(1 + 2;", "1 + 2 3;", "x = 2; y = ;" }) {
			Scope<Object> scope = new Scope<>();
			ParseResult parseResult = Parser.parseStatements(GRAMMAR, text);
			IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> evaluate(parseResult, scope), text);
			assertTrue(exception.getMessage().contains("Expected"), exception.getMessage());
			assertEquals(Collections.emptySet(), scope.getNames(), text);
		}
	}

	/**
	 * Parser and evaluation are recursive. A text must not be able to throw a {@link StackOverflowError} at the host.
	 */
	@Test
	void testTooDeeplyNestedText() {
		int depth = 100_000;
		String parentheses = String.join("", Collections.nCopies(depth, "(")) + "1" + String.join("", Collections.nCopies(depth, ")"));
		for (ParseResult parseResult : new ParseResult[]{ Parser.parseExpression(GRAMMAR, parentheses), Parser.parseStatements(GRAMMAR, parentheses + ";") }) {
			assertEquals(1, parseResult.getSyntaxErrors().size());
			assertEquals(Diagnostics.NESTED_TOO_DEEPLY, parseResult.getSyntaxErrors().get(0).getMessage());
		}
		// the parser needs no recursion for left-associative operators
		ParseResult sum = Parser.parseExpression(GRAMMAR, "1" + String.join("", Collections.nCopies(depth, "+1")));
		assertFalse(sum.hasSyntaxErrors());
		EvaluationException exception = assertThrows(EvaluationException.class, () -> evaluate(sum, new Scope<>()));
		assertInstanceOf(StackOverflowError.class, exception.getCause());
	}

	/**
	 * A forgotten registration is a bug of the language, not an error in the text
	 */
	@Test
	void testMissingNodeEvaluator() {
		Evaluator<Scope<Object>> evaluator = Evaluator.<Scope<Object>>builder().build();
		ParseResult parseResult = Parser.parseExpression(GRAMMAR, "1");
		IllegalStateException exception = assertThrows(IllegalStateException.class, () -> evaluator.evaluate(parseResult, new Scope<>()));
		assertTrue(exception.getMessage().contains(LiteralNode.class.getName()), exception.getMessage());
	}

	@Test
	void testAccessListener() throws EvaluationException {
		List<Object> arguments = new ArrayList<>();
		Evaluator<Scope<Object>> evaluator = evaluatorBuilder()
			.tags(Tags.builder().tag("sqrt", "math").build())
			.accessListener(access -> {
				assertEquals(Collections.singleton("math"), access.getTags());
				arguments.addAll(access.getArguments());
			})
			.build();
		assertEquals(4.0, evaluator.evaluate(Parser.parseExpression(GRAMMAR, "sqrt(16)"), new Scope<>()));
		assertEquals(Arrays.asList(16.0), arguments);
	}

	/**
	 * The constructs of this DSL are the names of functions, so it can use a tag file without further code
	 */
	@Test
	void testTagFile() throws TagFileException {
		Tags.Builder tags = Tags.builder();
		TagFile.parse("tag file v1.0\n@tag math; fast // Only calculates\n@function sqrt; math").addTo(tags, "function");
		Set<String> effectiveTags = new HashSet<>();
		List<String> descriptions = new ArrayList<>();
		Evaluator<Scope<Object>> evaluator = evaluatorBuilder()
			.tags(tags.build())
			.accessListener(access -> {
				effectiveTags.addAll(access.getTags(true));
				descriptions.add(access.getExpression() + ": " + access.getTagAssignments());
			})
			.build();
		assertDoesNotThrow(() -> evaluator.evaluate(Parser.parseExpression(GRAMMAR, "sqrt(16)"), new Scope<>()));
		assertEquals(new HashSet<>(Arrays.asList("math", "fast")), effectiveTags);
		assertEquals(Arrays.asList("sqrt(16): [math (Only calculates), assigned to sqrt, belongs to fast]"), descriptions);
	}

	/**
	 * The square root of a negative number shall be a case of its own
	 */
	@Test
	void testAccessTargets() throws EvaluationException {
		List<String> accesses = new ArrayList<>();
		Evaluator<Scope<Object>> evaluator = evaluatorBuilder()
			.tags(Tags.builder().tag("complex number", "unusual").build())
			.accessTargets(AccessTargets.builder()
				.provider("sqrt", call -> ((Number) call.getArgument(0)).doubleValue() < 0 ? Arrays.asList(AccessTarget.call("complex number", call.getArgument(0))) : Collections.emptyList())
				.build())
			.accessListener(access -> {
				accesses.add(access.getConstruct() + " " + access.getTags() + " " + access.getArguments());
				if (access.getTags().contains("unusual")) {
					throw new SecurityException("refused");
				}
			})
			.build();
		assertEquals(4.0, evaluator.evaluate(Parser.parseExpression(GRAMMAR, "sqrt(16)"), new Scope<>()));
		EvaluationException e = assertThrows(EvaluationException.class, () -> evaluator.evaluate(Parser.parseExpression(GRAMMAR, "sqrt(0-4)"), new Scope<>()));
		assertEquals("Access to complex number has been denied: refused", e.getMessage());
		assertEquals(Arrays.asList("sqrt [] [16.0]", "sqrt [] [-4.0]", "complex number [unusual] [-4.0]"), accesses);
	}

	/**
	 * The inheritance rule of a language can depend on the class of the object, here: a name also has the tags of this class
	 */
	@Test
	void testInheritanceDependsOnTargetClass() throws EvaluationException {
		Tags tags = Tags.builder()
			.tag(String.class, "text")
			.inheritance((construct, targetClass) -> targetClass == null ? Collections.emptyList() : Collections.singletonList(targetClass))
			.build();
		List<Set<String>> tagsOfAccesses = new ArrayList<>();
		Evaluator<Object> evaluator = Evaluator.<Object>builder()
			.on(NameNode.class, (node, target, run) -> {
				run.beforeAccess(node, node.getName(), AccessKind.READ, target, new Object[0]);
				return target;
			})
			.tags(tags)
			.accessListener(access -> tagsOfAccesses.add(access.getTags()))
			.build();
		ParseResult parseResult = Parser.parseExpression(GRAMMAR, "size");
		evaluator.evaluate(parseResult, "abc");
		evaluator.evaluate(parseResult, 1);
		evaluator.evaluate(parseResult, null);
		assertEquals(Arrays.asList(Collections.singleton("text"), Collections.emptySet(), Collections.emptySet()), tagsOfAccesses);
	}

	@Test
	void testAccessListenerCanBlockFunction() {
		Evaluator<Scope<Object>> evaluator = evaluatorBuilder()
			.accessListener(access -> {
				if ("sqrt".equals(access.getConstruct())) {
					throw new SecurityException("sqrt is not allowed");
				}
			})
			.build();
		ParseResult parseResult = Parser.parseExpression(GRAMMAR, "1 + sqrt(16)");
		EvaluationException e = assertThrows(EvaluationException.class, () -> evaluator.evaluate(parseResult, new Scope<>()));
		assertInstanceOf(SecurityException.class, e.getCause());
		assertEquals(4, e.getNode().getStart());
	}

	/**
	 * A node evaluator that catches the exception of a blocked access cannot continue the run
	 */
	@Test
	void testBlockedAccessEndsRun() {
		SecurityException denial = new SecurityException("sqrt is not allowed");
		Evaluator<Scope<Object>> evaluator = evaluatorBuilder()
			.accessListener(access -> { throw denial; })
			.on(BinaryOperationNode.class, (node, scope, run) -> {
				try {
					return run.evaluate(node.getRight(), scope);
				} catch (EvaluationException e) {
					return 0.0;
				}
			})
			.build();
		EvaluationException e = assertThrows(EvaluationException.class, () -> evaluator.evaluate(Parser.parseExpression(GRAMMAR, "1 + sqrt(16)"), new Scope<>()));
		assertSame(denial, e.getCause());
	}

	@Test
	void testTimeout() throws EvaluationException {
		Evaluator<Scope<Object>> evaluator = evaluatorBuilder()
			.timeout(Duration.ofMillis(200))
			// evaluates its argument again and again if it is not 0
			.on(CallNode.class, (node, scope, run) -> {
				while (!run.evaluate(node.getArguments().get(0), scope).equals(0.0)) {}
				return 0.0;
			})
			.build();
		ParseResult endless = Parser.parseExpression(GRAMMAR, "1 + repeat(1)");
		ExecutionAbortedError e = assertThrows(ExecutionAbortedError.class, () -> evaluator.evaluate(endless, new Scope<>()));
		assertEquals(AbortReason.TIMEOUT, e.getReason());
		// each run gets the full time
		assertEquals(1.0, evaluator.evaluate(Parser.parseExpression(GRAMMAR, "1 + repeat(0)"), new Scope<>()));
		assertThrows(IllegalArgumentException.class, () -> evaluatorBuilder().timeout(Duration.ZERO));
	}

	/**
	 * A function that swallows the interrupt of the watchdog has not finished its work, so its result is not returned
	 */
	@Test
	void testTimeoutInBlockingFunction() {
		Evaluator<Scope<Object>> evaluator = evaluatorBuilder()
			.timeout(Duration.ofMillis(100))
			.on(CallNode.class, (node, scope, run) -> {
				try {
					Thread.sleep(10_000);
				} catch (InterruptedException e) {
					// swallowed
				}
				return 0.0;
			})
			.build();
		ExecutionAbortedError e = assertThrows(ExecutionAbortedError.class, () -> evaluator.evaluate(Parser.parseExpression(GRAMMAR, "wait(1)"), new Scope<>()));
		assertEquals(AbortReason.TIMEOUT, e.getReason());
		assertFalse(Thread.interrupted());
	}

	/**
	 * With a guard, an abort also ends the parser
	 */
	@Test
	void testAbortOfParser() {
		assertFalse(RunGuard.run(Optional.empty(), guard -> Parser.parseExpression(GRAMMAR, "1 + 2", -1, guard)).hasSyntaxErrors());
		Thread.currentThread().interrupt();
		ExecutionAbortedError e = assertThrows(ExecutionAbortedError.class, () -> RunGuard.run(Optional.empty(), guard -> Parser.parseStatements(GRAMMAR, "1 + 2;", -1, guard)));
		assertTrue(Thread.interrupted());
		assertEquals(AbortReason.INTERRUPTED, e.getReason());
		assertEquals(0, e.getPosition());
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
		return EVALUATOR.evaluate(parseResult, scope);
	}
}
