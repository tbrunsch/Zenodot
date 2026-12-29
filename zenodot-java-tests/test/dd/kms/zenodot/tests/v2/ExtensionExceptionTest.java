package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.eval.ExecutionAbortedError;
import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.Token;
import dd.kms.zenodot.v2.java.api.*;
import dd.kms.zenodot.v2.java.api.eval.EvaluationContext;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.syntax.JavaGrammar;
import dd.kms.zenodot.v2.java.types.JavaTypes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * An exception in the handler of an extension is an exception of the script during the execution. Errors and signals of
 * Zenodot pass the handler unchanged.
 */
public class ExtensionExceptionTest
{
	/**
	 * A {@code List<Integer>} for the script
	 */
	private static final List<Object>	NUMBERS	= Arrays.asList(5, "no number");

	/**
	 * {@code #x}: twice the {@code Integer x}. The handler casts the operand without checking it.
	 */
	static final class TwiceNode extends AbstractNode
	{
		private final Node	operand;

		TwiceNode(int start, int end, Node operand) {
			super(start, end);
			this.operand = operand;
		}

		@Override
		public List<Node> getChildren() {
			return Collections.singletonList(operand);
		}
	}

	/**
	 * {@code run statement}: executes the statement
	 */
	static final class RunNode extends AbstractNode
	{
		private final Node	statement;

		RunNode(int start, int end, Node statement) {
			super(start, end);
			this.statement = statement;
		}

		@Override
		public List<Node> getChildren() {
			return Collections.singletonList(statement);
		}
	}

	/**
	 * {@code broken;}: its handler always fails
	 */
	static final class BrokenNode extends AbstractNode
	{
		BrokenNode(int start, int end) {
			super(start, end);
		}

		@Override
		public List<Node> getChildren() {
			return Collections.emptyList();
		}
	}

	static final class NodeWithoutHandler extends AbstractNode
	{
		NodeWithoutHandler(int start, int end) {
			super(start, end);
		}

		@Override
		public List<Node> getChildren() {
			return Collections.emptyList();
		}
	}

	static final class TestExtension implements ZenodotExtension
	{
		@Override
		public void configure(GrammarBuilder grammar, ResolverBuilder resolver) {
			grammar.prefix("#", TestExtension::parseTwice);
			grammar.statement("run", TestExtension::parseRun);
			resolver.handler(TwiceNode.class, TestExtension::evaluateTwice);
			resolver.handler(RunNode.class, TestExtension::evaluateRun);
			grammar.statement("broken", TestExtension::parseBroken);
			// nobody has registered a handler for this node
			grammar.prefix("%%", (parser, token) -> new NodeWithoutHandler(token.getStart(), token.getEnd()));
			resolver.handler(BrokenNode.class, (node, ctx) -> { throw new UnsupportedOperationException(); });
		}

		private static Node parseTwice(Parser parser, Token token) {
			Node operand = parser.parseExpression(JavaGrammar.MEMBER_ACCESS - 1);
			return new TwiceNode(token.getStart(), Math.max(operand.getEnd(), token.getEnd()), operand);
		}

		private static Node parseRun(Parser parser) {
			Token token = parser.next();
			Node statement = parser.parseStatement();
			return new RunNode(token.getStart(), Math.max(statement.getEnd(), token.getEnd()), statement);
		}

		private static Node parseBroken(Parser parser) {
			Token token = parser.next();
			parser.expect(";");
			return new BrokenNode(token.getStart(), parser.getPosition());
		}

		private static Value evaluateTwice(TwiceNode node, EvaluationContext ctx) {
			Value operand = ctx.evaluateObject(node.operand);
			if (!ctx.isEvaluateValues() || operand.isIndeterminate()) {
				return Value.indeterminate(JavaTypes.of(int.class));
			}
			return ctx.createValue(2 * (Integer) operand.getObject(), JavaTypes.of(int.class));
		}

		private static Value evaluateRun(RunNode node, EvaluationContext ctx) {
			ctx.evaluate(node.statement);
			return Value.VOID;
		}
	}

	@Test
	public void testScriptCatchesException() throws ParseException {
		assertEquals(10, evaluate("return #numbers.get(0);"));
		assertEquals("caught", evaluate("try { return #numbers.get(1); } catch (ClassCastException e) { return \"caught\"; }"));
		assertEquals("caught", evaluate("try { run { int i = #numbers.get(1); } } catch (ClassCastException e) { return \"caught\"; } return null;"));
	}

	@Test
	public void testUncaughtException() {
		// the position is that of the node whose handler failed, not that of the node around it
		String code = "run { int i = 1 + #numbers.get(1); }";
		EvaluationException exception = assertThrows(EvaluationException.class, () -> evaluate(code));
		assertEquals(code.indexOf('#'), exception.getPosition());
		assertInstanceOf(ClassCastException.class, exception.getCause());
	}

	@Test
	public void testZenodotSignalsPassHandlers() throws ParseException {
		assertEquals(1, evaluate("run return 1;"));
		assertEquals(3, evaluate("int i = 0; while (true) { i++; run if (i < 3) continue; run break; } return i;"));
		assertEquals(2, evaluate("return switch (1) { default -> { run yield 2; } };"));
		// an exception of the script keeps its position
		String code = "run throw new IllegalStateException();";
		EvaluationException exception = assertThrows(EvaluationException.class, () -> evaluate(code));
		assertEquals(code.indexOf("throw"), exception.getPosition());
		assertInstanceOf(IllegalStateException.class, exception.getCause());
	}

	/**
	 * A forgotten registration is a bug of the extension, not an error in the text
	 */
	@Test
	public void testMissingHandler() {
		IllegalStateException exception = assertThrows(IllegalStateException.class, () -> evaluate("int i = 1; try { i = %%; } catch (Throwable t) { }"));
		assertTrue(exception.getMessage().contains(NodeWithoutHandler.class.getName()), exception.getMessage());
	}

	/**
	 * A handler that forgets to check whether a value is known fails at once
	 */
	@Test
	public void testUnknownValue() {
		Value unknownValue = Value.indeterminate(JavaTypes.of(int.class));
		assertThrows(IllegalStateException.class, unknownValue::getObject);
		assertSame(Value.INDETERMINATE, unknownValue.getObjectOrIndeterminate());
	}

	@Test
	public void testScriptCannotCatchZenodotErrors() {
		assertThrows(SemanticException.class, () -> evaluate("try { run unknown(); } catch (Throwable t) { }"));

		ExecutionAbortedException aborted = assertThrows(ExecutionAbortedException.class, () -> evaluate("try { run while (true) { } } catch (Throwable t) { }"));
		assertInstanceOf(ExecutionAbortedError.class, aborted.getCause());

		EvaluationException denied = assertThrows(EvaluationException.class, () -> evaluate("try { run System.gc(); } catch (Throwable t) { }"));
		assertInstanceOf(SecurityException.class, denied.getCause());
	}

	/**
	 * The value of the field is known without executing the code, but the analysis ignores it
	 */
	@Test
	public void testKnownValueInCode() throws ParseException {
		assertEquals("caught", evaluate("try { return #box.value; } catch (ClassCastException e) { return \"caught\"; }"));
		EvaluationException exception = assertThrows(EvaluationException.class, () -> evaluate("return #box.value;"));
		assertInstanceOf(ClassCastException.class, exception.getCause());
	}

	/**
	 * In expressions, the analysis uses values under mixed typing. If the handler fails for them, then only the types count, and
	 * the execution reports the exception
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testKnownValueInExpression(EvaluationMode mode) {
		ExpressionParser parser = createParserBuilder(mode).createExpressionParser();
		EvaluationException exception = assertThrows(EvaluationException.class, () -> parser.evaluate("1 + #box.value", null));
		assertEquals(4, exception.getPosition());
		assertTrue(exception.getMessage().contains("ClassCastException"), exception.getMessage());
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testKnownValueInCompletion(EvaluationMode mode) throws ParseException {
		ExpressionParser parser = createParserBuilder(mode).createExpressionParser();
		String expression = "#box.value + numb";
		if (mode == EvaluationMode.DYNAMIC_TYPING) {
			// completion executes the text before the caret
			ParseException exception = assertThrows(EvaluationException.class, () -> parser.getCompletions(expression, expression.length(), null));
			assertEquals(0, exception.getPosition());
			return;
		}
		assertTrue(parser.getCompletions(expression, expression.length(), null).stream().anyMatch(completion -> completion.getTextToInsert().equals("numbers")));
	}

	/**
	 * Otherwise, the first test would need its time for the class index
	 */
	@BeforeAll
	public static void preloadClasses() {
		Parsers.preloadClasses();
	}

	/**
	 * A handler that fails without values has a bug
	 */
	@Test
	public void testBugInHandler() {
		assertThrows(UnsupportedOperationException.class, () -> evaluate("broken;"));
	}

	private static Object evaluate(String code) throws ParseException {
		return createParserBuilder(EvaluationMode.STATIC_TYPING).createCodeParser().evaluate(code, null);
	}

	private static ParserBuilder createParserBuilder(EvaluationMode mode) {
		Box<Object> box = new Box<>();
		box.value = "no number";
		Variables variables = Variables.create()
			.createVariable("numbers", JavaTypes.parameterized(List.class, Integer.class), NUMBERS, true)
			.createVariable("box", JavaTypes.parameterized(Box.class, Integer.class), box, true);
		return Parsers.createParserBuilder(ParserSettingsBuilder.create()
				.evaluationMode(mode)
				.timeout(Duration.ofSeconds(1))
				.accessListener(access -> {
					if (access.getConstruct().toString().contains("System.gc")) {
						throw new SecurityException("denied");
					}
				})
				.extension(new TestExtension())
				.build())
			.variables(variables);
	}

	public static class Box<T>
	{
		public T	value;
	}
}
