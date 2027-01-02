package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.CompiledExpression;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.ResolverBuilder;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.api.ZenodotExtension;
import dd.kms.zenodot.v2.java.syntax.JavaGrammar;
import dd.kms.zenodot.v2.java.types.JavaTypes;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * The methods found for a call are cached. The result must not depend on earlier executions of the same call.
 */
public class MethodLookupTest
{
	/**
	 * Under dynamic typing, the class of the target can change from one execution of a call to the next
	 */
	@Test
	public void testTargetsOfDifferentClasses() throws ParseException {
		ExpressionParser parser = Parsers.createExpressionParser(ParserSettingsBuilder.create().evaluationMode(EvaluationMode.DYNAMIC_TYPING).build());
		CompiledExpression length = parser.compile("value.length()", new Holder("abc"));
		assertEquals(3, length.evaluate(new Holder("abc")));
		assertEquals(1, length.evaluate(new Holder(new StringBuilder("a"))));
		assertEquals(4, length.evaluate(new Holder("abcd")));
	}

	/**
	 * {@code String} also contains {@code compareTo(Object)}, which the compiler has generated. Java does not know it.
	 */
	@Test
	public void testBridgeMethod() throws ParseException {
		CodeParser parser = Parsers.createCodeParser(ParserSettingsBuilder.create().importPackages(Arrays.asList("java.util")).build());
		assertThrows(SemanticException.class, () -> parser.evaluate("return \"a\".compareTo(new HashSet<String>());"));
		assertThrows(SemanticException.class, () -> parser.evaluate("return \"a\".compareTo(5);"));
		assertThrows(SemanticException.class, () -> parser.evaluate("Object o = \"a\"; return \"a\".compareTo(o);"));
		// generated as well, but with the same parameters
		assertEquals(1, parser.evaluate("return new StringBuilder(\"a\").length();"));
	}

	/**
	 * The extension operator {@code both} calls two methods for one node
	 */
	@Test
	public void testSeveralMethodsForOneNode() throws ParseException {
		for (EvaluationMode mode : EvaluationMode.values()) {
			ExpressionParser parser = Parsers.createExpressionParser(ParserSettingsBuilder.create().evaluationMode(mode).extension(new BothExtension()).build());
			assertEquals(" A |a", parser.evaluate("both \" a \""), mode.toString());
		}
	}

	private static final class BothNode extends AbstractNode
	{
		final Node	operand;

		BothNode(int start, int end, Node operand) {
			super(start, end);
			this.operand = operand;
		}

		@Override
		public List<Node> getChildren() {
			return children(operand);
		}
	}

	private static final class BothExtension implements ZenodotExtension
	{
		@Override
		public void configure(GrammarBuilder grammar, ResolverBuilder resolver) {
			grammar.prefix("both", (parser, token) -> {
				Node operand = parser.parseExpression(JavaGrammar.MEMBER_ACCESS - 1);
				return new BothNode(token.getStart(), Math.max(operand.getEnd(), token.getEnd()), operand);
			});
			resolver.handler(BothNode.class, (node, ctx) -> {
				Value operand = ctx.evaluateObject(node.operand);
				Value upperCase = ctx.accessMember(node, operand, new NameNode(node.getStart(), node.getEnd(), "toUpperCase"), Collections.emptyList());
				Value trimmed = ctx.accessMember(node, operand, new NameNode(node.getStart(), node.getEnd(), "trim"), Collections.emptyList());
				return upperCase.isIndeterminate() || trimmed.isIndeterminate()
					? Value.indeterminate(JavaTypes.of(String.class))
					: Value.of(upperCase.getObject() + "|" + trimmed.getObject(), JavaTypes.of(String.class));
			});
		}
	}

	public static class Holder
	{
		public final Object	value;

		Holder(Object value) {
			this.value = value;
		}
	}
}
