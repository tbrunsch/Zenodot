package dd.kms.zenodot.documentation;

import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.access.Tags;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.eval.AbortReason;
import dd.kms.zenodot.v2.core.eval.EvaluationException;
import dd.kms.zenodot.v2.core.eval.EvaluationRun;
import dd.kms.zenodot.v2.core.eval.Evaluator;
import dd.kms.zenodot.v2.core.eval.ExecutionAbortedError;
import dd.kms.zenodot.v2.core.eval.Scope;
import dd.kms.zenodot.v2.core.grammar.Grammar;
import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.ErrorNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.nodes.Nodes;
import dd.kms.zenodot.v2.core.nodes.SequenceNode;
import dd.kms.zenodot.v2.core.operators.BinaryOperationNode;
import dd.kms.zenodot.v2.core.operators.NumericOperations;
import dd.kms.zenodot.v2.core.operators.OperatorParselets;
import dd.kms.zenodot.v2.core.operators.UnaryOperationNode;
import dd.kms.zenodot.v2.core.parselets.*;
import dd.kms.zenodot.v2.core.parser.Diagnostic;
import dd.kms.zenodot.v2.core.parser.ParseResult;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.parser.TextPosition;
import dd.kms.zenodot.v2.core.tokens.StandardTokens;
import dd.kms.zenodot.v2.core.tokens.Token;
import dd.kms.zenodot.v2.core.tokens.TokenRules;
import dd.kms.zenodot.v2.core.tokens.TokenType;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.*;
import java.util.function.DoubleUnaryOperator;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The formula language of {@code docs/IntroductionCore.md}: {@code x = 2; y = x * 3; if(x < y; sqrt(y - x); x - y);}. It is built with the
 * core alone.
 */
public class FormulaTest
{
	private static final String	SCRIPT	= "x = 2; y = x * 3; if(x < y; sqrt(y - x); x - y);";

	/*
	 * The language
	 */
	private static final int	ASSIGNMENT		= 10;
	private static final int	COMPARISON		= 20;
	private static final int	ADDITION		= 30;
	private static final int	MULTIPLICATION	= 40;
	private static final int	SIGN			= 50;
	private static final int	CALL			= 60;

	private static GrammarBuilder createGrammarBuilder() {
		return Grammar.builder()
			.trivia(TokenRules.whitespace())
			.tokens(StandardTokens.decimalNumbers(), StandardTokens.identifiers())
			.prefix(StandardTokens.DECIMAL_NUMBER, Parselets.literal(Double::parseDouble))
			.prefix(StandardTokens.IDENTIFIER, Parselets.name())
			.prefix("(", Parselets.parentheses(")"))
			.prefix("-", OperatorParselets.prefix(SIGN))
			.prefix("if", FormulaTest::parseIf)
			.infix("(", CALL, Parselets.call(",", ")"))
			.infix("=", ASSIGNMENT, FormulaTest::parseAssignment)
			.infix("<", COMPARISON, OperatorParselets.binary())
			.infix("+", ADDITION, OperatorParselets.binary())
			.infix("-", ADDITION, OperatorParselets.binary())
			.infix("*", MULTIPLICATION, OperatorParselets.binary())
			.defaultStatement(Parselets.expressionStatement(";"));
	}

	private static final Grammar	GRAMMAR	= createGrammarBuilder().build();

	private static Node parseIf(Parser parser, Token token) {
		parser.expect("(");
		List<Node> arguments = Parselets.parseList(parser, ";", ")");
		NameNode callee = new NameNode(token.getStart(), token.getEnd(), token.getText());
		return new CallNode(token.getStart(), parser.getPosition(), callee, arguments);
	}

	private static Node parseAssignment(Parser parser, Node left, Token token, int bindingPower) {
		if (!(left instanceof NameNode || left instanceof ErrorNode)) {
			parser.reportError(left.getStart(), left.getEnd(), "Only a variable can get a value");
		}
		Node value = parser.parseExpression(bindingPower - 1);
		return new AssignmentNode(left, value);
	}

	private static final class AssignmentNode extends AbstractNode
	{
		private final Node	variable;
		private final Node	value;

		AssignmentNode(Node variable, Node value) {
			super(variable.getStart(), value.getEnd());
			this.variable = variable;
			this.value = value;
		}

		@Override
		public List<Node> getChildren() {
			return Arrays.asList(variable, value);
		}
	}

	private static Evaluator.Builder<Scope<Object>> createEvaluatorBuilder(Map<String, DoubleUnaryOperator> functions) {
		return Evaluator.<Scope<Object>>builder()
			.on(SequenceNode.class, FormulaTest::evaluateSequence)
			.on(ExpressionStatementNode.class, (node, scope, run) -> run.evaluate(node.getExpression(), scope))
			.on(LiteralNode.class, (node, scope, run) -> node.getValue())
			.on(NameNode.class, FormulaTest::evaluateName)
			.on(ParenthesizedNode.class, (node, scope, run) -> run.evaluate(node.getExpression(), scope))
			.on(UnaryOperationNode.class, (node, scope, run) -> -evaluateNumber(node.getOperand(), scope, run))
			.on(BinaryOperationNode.class, FormulaTest::evaluateBinaryOperation)
			.on(AssignmentNode.class, FormulaTest::evaluateAssignment)
			.on(CallNode.class, (node, scope, run) -> evaluateCall(node, scope, run, functions));
	}

	@Nullable
	private static Object evaluateSequence(SequenceNode node, Scope<Object> scope, EvaluationRun<Scope<Object>> run) throws EvaluationException {
		Object result = null;
		for (Node statement : node.getStatements()) {
			result = run.evaluate(statement, scope);
		}
		return result;
	}

	private static Object evaluateName(NameNode node, Scope<Object> scope, EvaluationRun<Scope<Object>> run) throws EvaluationException {
		if (!scope.isDeclared(node.getName())) {
			throw new EvaluationException(node, "Unknown variable '" + node.getName() + "'");
		}
		return scope.lookup(node.getName());
	}

	private static double evaluateNumber(Node node, Scope<Object> scope, EvaluationRun<Scope<Object>> run) throws EvaluationException {
		Object value = run.evaluate(node, scope);
		if (!(value instanceof Number)) {
			throw new EvaluationException(node, "Expected a number, but got " + value);
		}
		return ((Number) value).doubleValue();
	}

	private static Object evaluateBinaryOperation(BinaryOperationNode node, Scope<Object> scope, EvaluationRun<Scope<Object>> run) throws EvaluationException {
		double left = evaluateNumber(node.getLeft(), scope, run);
		double right = evaluateNumber(node.getRight(), scope, run);
		return node.getOperator().equals("<") ? (Object) (left < right) : NumericOperations.arithmetic(node.getOperator(), left, right);
	}

	private static Object evaluateAssignment(AssignmentNode node, Scope<Object> scope, EvaluationRun<Scope<Object>> run) throws EvaluationException {
		String name = ((NameNode) node.variable).getName();
		Object value = run.evaluate(node.value, scope);
		if (scope.isDeclaredLocally(name)) {
			scope.update(name, value);
		} else {
			scope.declare(name, value);
		}
		return value;
	}

	private static Object evaluateCall(CallNode node, Scope<Object> scope, EvaluationRun<Scope<Object>> run, Map<String, DoubleUnaryOperator> functions) throws EvaluationException {
		Node callee = node.getCallee();
		List<Node> arguments = node.getArguments();
		String name = callee instanceof NameNode ? ((NameNode) callee).getName() : "";
		if (name.equals("if")) {
			return evaluateIf(node, scope, run);
		}
		DoubleUnaryOperator function = functions.get(name);
		if (function == null) {
			throw new EvaluationException(callee, "Unknown function");
		}
		if (arguments.size() != 1) {
			throw new EvaluationException(node, "'" + name + "' needs 1 argument");
		}
		double argument = evaluateNumber(arguments.get(0), scope, run);
		run.beforeAccess(callee, name, AccessKind.CALL, null, new Object[]{ argument });
		try {
			return function.applyAsDouble(argument);
		} catch (RuntimeException e) {
			throw new EvaluationException(node, "'" + name + "' failed: " + e.getMessage(), e);
		}
	}

	private static Object evaluateIf(CallNode node, Scope<Object> scope, EvaluationRun<Scope<Object>> run) throws EvaluationException {
		List<Node> arguments = node.getArguments();
		if (arguments.size() != 3) {
			throw new EvaluationException(node, "'if' needs a condition and two values");
		}
		Object condition = run.evaluate(arguments.get(0), scope);
		if (!(condition instanceof Boolean)) {
			throw new EvaluationException(arguments.get(0), "Expected a condition, but got " + condition);
		}
		return run.evaluate(arguments.get((Boolean) condition ? 1 : 2), scope);
	}

	private static List<String> complete(String text, int caretPosition, Set<String> functionNames) {
		Node root = Parser.parseStatements(GRAMMAR, text, caretPosition).getRoot();
		List<Node> path = Nodes.getPathAt(root, caretPosition);
		Node node = path.get(path.size() - 1);
		if (!(node instanceof NameNode || node instanceof ErrorNode)) {
			return Collections.emptyList();
		}
		String typedText = text.substring(node.getStart(), caretPosition);
		Set<String> names = new TreeSet<>(functionNames);
		Nodes.visit(root, assignment -> {
			if (assignment instanceof AssignmentNode && assignment.getEnd() < caretPosition) {
				names.add(Nodes.getText(((AssignmentNode) assignment).variable, text));
			}
		});
		return names.stream().filter(name -> name.startsWith(typedText)).collect(Collectors.toList());
	}

	private static final Map<String, DoubleUnaryOperator>	FUNCTIONS	= Collections.singletonMap("sqrt", Math::sqrt);
	private static final Evaluator<Scope<Object>>			EVALUATOR	= createEvaluatorBuilder(FUNCTIONS).build();

	/*
	 * 1. The language
	 */
	@Test
	public void testScript() throws EvaluationException {
		assertEquals(2.0, evaluate(SCRIPT));
		assertEquals(3.0, evaluate("sqrt(9);"));
		assertEquals(3.0, evaluate("x = 2; y = 3; z = if(x < y; x; y) + 1;"));
		assertEquals(2.0, evaluate("x = 2; (x);"));
		assertEquals(Arrays.asList(
			"SequenceNode 'y = x * 3;'",
			"  ExpressionStatementNode 'y = x * 3;'",
			"    AssignmentNode 'y = x * 3'",
			"      NameNode 'y'",
			"      BinaryOperationNode 'x * 3'",
			"        NameNode 'x'",
			"        LiteralNode '3'"), describe(Parser.parseStatements(GRAMMAR, "y = x * 3;")));
	}

	/*
	 * 2. Who gets the operand?
	 */
	@Test
	public void testBindingPowers() throws EvaluationException {
		assertEquals(Arrays.asList(
			"BinaryOperationNode '1 - 2 * 3 - 4'",
			"  BinaryOperationNode '1 - 2 * 3'",
			"    LiteralNode '1'",
			"    BinaryOperationNode '2 * 3'",
			"      LiteralNode '2'",
			"      LiteralNode '3'",
			"  LiteralNode '4'"), describe(Parser.parseExpression(GRAMMAR, "1 - 2 * 3 - 4")));
		assertEquals(-9.0, evaluate("1 - 2 * 3 - 4;"));
		assertEquals(1.0, evaluate("-2 + 3;"));
		assertEquals(-5.0, evaluate("-(2 + 3);"));
		assertEquals(5.0, evaluate("2 - -3;"));

		Grammar weakSign = createGrammarBuilder().prefix("-", OperatorParselets.prefix(0)).build();
		assertEquals(-5.0, EVALUATOR.evaluate(Parser.parseStatements(weakSign, "-2 + 3;"), new Scope<>()));
	}

	/*
	 * 3. An own infix parselet
	 */
	@Test
	public void testAssignment() throws EvaluationException {
		assertEquals(10.0, evaluate("a = b = 5; a + b;"));
		assertErrors("5 = 3;", "0: Only a variable can get a value");
		assertErrors("1 + x = 3;", "0: Only a variable can get a value");
		assertErrors("(x) = 3;", "0: Only a variable can get a value");
		assertErrors("x = ;", "4: Expected an expression, but found ';'");
		assertErrors("= 3;", "0: Expected an expression, but found '='");
	}

	/*
	 * 4. Tokens
	 */
	@Test
	public void testTokens() throws EvaluationException {
		assertEquals(4.0, evaluate("iffy = 3; iffy + 1;"));
		assertTrue(Parser.parseStatements(GRAMMAR, "if = 3;").hasSyntaxErrors());
		assertTrue(Parser.parseStatements(GRAMMAR, "x <= 3;").hasSyntaxErrors());

		Grammar grammar = createGrammarBuilder().infix("<=", COMPARISON, OperatorParselets.binary()).build();
		assertFalse(Parser.parseStatements(grammar, "x<=3;").hasSyntaxErrors());
		assertEquals(0.0015, evaluate("1.5E-3;"));
	}

	@Test
	public void testOrderOfTokenRules() {
		TokenType channel = new TokenType("channel");
		Grammar grammar = createGrammarBuilder()
			.tokens(TokenRules.pattern(channel, "ch[0-9]+"))
			.prefix(channel, (parser, token) -> new ChannelNode(token))
			.build();
		assertInstanceOf(ChannelNode.class, Parser.parseExpression(grammar, "ch5").getRoot());
		assertInstanceOf(NameNode.class, Parser.parseExpression(grammar, "ch5a").getRoot());
		assertInstanceOf(NameNode.class, Parser.parseExpression(grammar, "chart").getRoot());
	}

	private static final class ChannelNode extends AbstractNode
	{
		ChannelNode(Token token) {
			super(token.getStart(), token.getEnd());
		}

		@Override
		public List<Node> getChildren() {
			return Collections.emptyList();
		}
	}

	/*
	 * 5. Errors in the text
	 */
	@Test
	public void testSyntaxErrors() {
		assertErrors("x = (1 + 2 3) * 4; y = ;", "11: Expected ')', but found '3'", "23: Expected an expression, but found ';'");
		assertErrors("x = (1 + 2; y = 5;", "10: Expected ')', but found ';'");
		assertErrors("x = 2 y = 3;", "6: Expected ';', but found 'y'");
		assertErrors("if(x < y; 1", "11: Expected ';' or ')'");
		assertErrors("x = sqrt(4 5);", "11: Expected ',' or ')', but found '5'");

		String text = "x = 2;\ny = x * ;";
		Diagnostic error = Parser.parseStatements(GRAMMAR, text).getSyntaxErrors().get(0);
		assertEquals("line 2, column 9", TextPosition.of(text, error.getStart()).toString());
	}

	/*
	 * 6. Evaluation
	 */
	@Test
	public void testScopes() throws EvaluationException {
		Scope<Object> applicationVariables = new Scope<>();
		applicationVariables.declare("x", 1.0);
		assertEquals(3.0, EVALUATOR.evaluate(Parser.parseStatements(GRAMMAR, "y = x + 1; x = 3; x;"), applicationVariables.createChild()));
		assertEquals(1.0, applicationVariables.lookup("x"));
		assertFalse(applicationVariables.isDeclared("y"));
	}

	@Test
	public void testEvaluationErrors() {
		assertEvaluationError("1 + y;", 4, "Unknown variable 'y'");
		assertEvaluationError("1 + (2 < 3);", 4, "Expected a number, but got true");
		assertEvaluationError("if(1; 2; 3);", 3, "Expected a condition, but got 1.0");
		assertEvaluationError("if(1 < 2; 3);", 0, "'if' needs a condition and two values");
		assertEvaluationError("x = cos(1);", 4, "Unknown function");
		assertEvaluationError("(1)(2);", 0, "Unknown function");
		assertEvaluationError("sqrt();", 0, "'sqrt' needs 1 argument");
		assertEvaluationError("sqrt(1, 2);", 0, "'sqrt' needs 1 argument");
	}

	@Test
	public void testFailingFunction() {
		IllegalStateException failure = new IllegalStateException("no connection");
		Evaluator<Scope<Object>> evaluator = createEvaluatorBuilder(Collections.singletonMap("measure", x -> { throw failure; })).build();
		EvaluationException e = assertThrows(EvaluationException.class, () -> evaluator.evaluate(Parser.parseStatements(GRAMMAR, "1 + measure(5);"), new Scope<>()));
		assertEquals("'measure' failed: no connection", e.getMessage());
		assertEquals(4, e.getNode().getStart());
		assertSame(failure, e.getCause());
	}

	/*
	 * 7. Timeout and access listeners
	 */
	@Test
	public void testTimeout() {
		Evaluator<Scope<Object>> evaluator = createEvaluatorBuilder(Collections.singletonMap("measure", FormulaTest::waitForDevice))
			.timeout(Duration.ofMillis(100))
			.build();
		ExecutionAbortedError e = assertThrows(ExecutionAbortedError.class, () -> evaluator.evaluate(Parser.parseStatements(GRAMMAR, "measure(5);"), new Scope<>()));
		assertEquals(AbortReason.TIMEOUT, e.getReason());
	}

	private static double waitForDevice(double x) {
		try {
			Thread.sleep(60_000);
			return x;
		} catch (InterruptedException e) {
			throw new IllegalStateException("interrupted", e);
		}
	}

	@Test
	public void testAccessListener() throws EvaluationException {
		List<Double> voltages = new ArrayList<>();
		Map<String, DoubleUnaryOperator> functions = new HashMap<>(FUNCTIONS);
		functions.put("setVoltage", voltage -> {
			voltages.add(voltage);
			return voltage;
		});
		Evaluator<Scope<Object>> evaluator = createEvaluatorBuilder(functions)
			.tags(Tags.builder().tag("setVoltage", "device").build())
			.accessListener(access -> {
				if (access.getTags().contains("device") && (Double) access.getArguments().get(0) > 10) {
					throw new SecurityException("At most 10 V are allowed");
				}
			})
			.build();
		assertEquals(7.0, evaluator.evaluate(Parser.parseStatements(GRAMMAR, "setVoltage(4) + sqrt(9);"), new Scope<>()));
		EvaluationException e = assertThrows(EvaluationException.class, () -> evaluator.evaluate(Parser.parseStatements(GRAMMAR, "setVoltage(5); setVoltage(12);"), new Scope<>()));
		assertEquals("Access to setVoltage has been denied: At most 10 V are allowed", e.getMessage());
		assertEquals(15, e.getNode().getStart());
		assertEquals(Arrays.asList(4.0, 5.0), voltages);
	}

	/*
	 * 8. Completion
	 */
	@Test
	public void testCompletion() {
		assertCompletions("radius = 2; x = rad|", "radius");
		assertCompletions("radius = 2; x = |", "radius", "sqrt");
		assertCompletions("radius = 2; x = r| * 3; y = 4;", "radius");
		assertCompletions("radius = 2; if(|", "radius", "sqrt");
		assertCompletions("radius = 2; |", "radius", "sqrt");
		// a variable is not known within its own assignment
		assertCompletions("radius = r|");
		// after a name or a number, only an operator can follow
		assertCompletions("radius = 2; radius |");
		assertCompletions("radius = 2|");
	}

	private static void assertCompletions(String textWithCaret, String... expected) {
		int caretPosition = textWithCaret.indexOf('|');
		assertEquals(Arrays.asList(expected), complete(textWithCaret.replace("|", ""), caretPosition, FUNCTIONS.keySet()), textWithCaret);
	}

	/*
	 * 9. Extending a finished language
	 */
	@Test
	public void testExtension() throws EvaluationException {
		List<Object> output = new ArrayList<>();
		GrammarBuilder builder = GRAMMAR.toBuilder();
		builder.statement(builder.contextualKeyword("print"), FormulaTest::parsePrint);
		Grammar grammar = builder.build();
		Evaluator<Scope<Object>> evaluator = createEvaluatorBuilder(FUNCTIONS)
			.on(PrintNode.class, (node, scope, run) -> {
				Object value = run.evaluate(node.expression, scope);
				output.add(value);
				return value;
			})
			.build();
		evaluator.evaluate(Parser.parseStatements(grammar, "x = 2; print x * 3;"), new Scope<>());
		assertEquals(Collections.singletonList(6.0), output);

		// "print" is still a valid name
		assertEquals(4.0, evaluator.evaluate(Parser.parseStatements(grammar, "print = 5; print - 1;"), new Scope<>()));
		assertEquals(4.0, evaluator.evaluate(Parser.parseStatements(grammar, "print = 5; print -1;"), new Scope<>()));
		assertEquals(1, output.size());
		// the original grammar does not know the statement
		assertErrors("x = 2; print x * 3;", "13: Expected ';', but found 'x'");
	}

	@Test
	public void testSecondParseletForToken() throws EvaluationException {
		GrammarBuilder builder = GRAMMAR.toBuilder();
		builder.prefix(StandardTokens.IDENTIFIER, (parser, token) -> token.getText().equals("pi")
			? new LiteralNode(token.getStart(), token.getEnd(), token.getText(), Math.PI)
			: null);
		Grammar grammar = builder.build();
		assertEquals(2 * Math.PI, EVALUATOR.evaluate(Parser.parseStatements(grammar, "x = 2; pi * x;"), new Scope<>()));
		List<Diagnostic> errors = Parser.parseStatements(grammar, "pi = 3;").getSyntaxErrors();
		assertEquals(1, errors.size());
		assertEquals("Only a variable can get a value", errors.get(0).getMessage());

		// an infix parselet that declines: the old one is only asked if it has the same binding power
		Grammar sameBindingPower = GRAMMAR.toBuilder().infix("-", ADDITION, (parser, left, token, bindingPower) -> null).build();
		assertFalse(Parser.parseStatements(sameBindingPower, "3 - 1;").hasSyntaxErrors());
		Grammar otherBindingPower = GRAMMAR.toBuilder().infix("-", MULTIPLICATION, (parser, left, token, bindingPower) -> null).build();
		assertTrue(Parser.parseStatements(otherBindingPower, "3 - 1;").hasSyntaxErrors());
	}

	@Nullable
	private static Node parsePrint(Parser parser) {
		Token print = parser.next();
		if (!parser.isAt(StandardTokens.IDENTIFIER) && !parser.isAt(StandardTokens.DECIMAL_NUMBER)) {
			return null;
		}
		Node expression = parser.parseExpression();
		parser.expect(";");
		return new PrintNode(print.getStart(), parser.getPosition(), expression);
	}

	private static final class PrintNode extends AbstractNode
	{
		private final Node	expression;

		PrintNode(int start, int end, Node expression) {
			super(start, end);
			this.expression = expression;
		}

		@Override
		public List<Node> getChildren() {
			return Collections.singletonList(expression);
		}
	}

	/*
	 * 10. Mistakes of a language author
	 */
	@Test
	public void testDetectedMistakes() {
		GrammarBuilder missingRule = Grammar.builder().prefix(StandardTokens.IDENTIFIER, Parselets.name());
		assertThrows(IllegalStateException.class, missingRule::build);

		Grammar missingSymbol = createGrammarBuilder().infix("<", COMPARISON, (parser, left, token, bindingPower) -> {
			parser.accept("->");
			return left;
		}).build();
		assertThrows(IllegalStateException.class, () -> Parser.parseExpression(missingSymbol, "x < 3"));

		Evaluator<Scope<Object>> missingFunction = Evaluator.<Scope<Object>>builder().build();
		assertThrows(IllegalStateException.class, () -> missingFunction.evaluate(Parser.parseExpression(GRAMMAR, "1"), new Scope<>()));
	}

	/**
	 * A forgotten keyword is not detected: the statement works, but the word is still a name
	 */
	@Test
	public void testForgottenKeyword() {
		GrammarBuilder builder = createGrammarBuilder().statement("copy", FormulaTest::parseCopy);
		Grammar forgotten = builder.build();
		assertFalse(Parser.parseStatements(forgotten, "copy x to y;").hasSyntaxErrors());
		assertFalse(Parser.parseStatements(forgotten, "copy to to y;").hasSyntaxErrors());

		builder.symbol("to");
		Grammar registered = builder.build();
		assertFalse(Parser.parseStatements(registered, "copy x to y;").hasSyntaxErrors());
		assertTrue(Parser.parseStatements(registered, "copy to to y;").hasSyntaxErrors());
	}

	private static Node parseCopy(Parser parser) {
		Token copy = parser.next();
		Token source = parser.expect(StandardTokens.IDENTIFIER, "a variable");
		parser.expect("to");
		parser.expect(StandardTokens.IDENTIFIER, "a variable");
		parser.expect(";");
		return new NameNode(copy.getStart(), parser.getPosition(), source.getText());
	}

	/*
	 * Utility methods
	 */
	private static Object evaluate(String text) throws EvaluationException {
		return EVALUATOR.evaluate(Parser.parseStatements(GRAMMAR, text), new Scope<>());
	}

	private static List<String> describe(ParseResult parseResult) {
		assertEquals(Collections.emptyList(), parseResult.getSyntaxErrors());
		return Arrays.asList(Nodes.describe(parseResult.getRoot(), parseResult.getText()).trim().split("\n"));
	}

	private static void assertErrors(String text, String... expected) {
		assertEquals(Arrays.asList(expected), Parser.parseStatements(GRAMMAR, text).getSyntaxErrors().stream()
			.map(error -> error.getStart() + ": " + error.getMessage())
			.collect(Collectors.toList()), text);
	}

	private static void assertEvaluationError(String text, int position, String message) {
		EvaluationException e = assertThrows(EvaluationException.class, () -> evaluate(text), text);
		assertEquals(message, e.getMessage(), text);
		assertEquals(position, e.getNode().getStart(), text);
	}
}
