package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.Token;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.ResolverBuilder;
import dd.kms.zenodot.v2.java.api.ZenodotExtension;
import dd.kms.zenodot.v2.java.api.eval.EvaluationContext;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.syntax.JavaGrammar;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The settings an extension gets from the context have the evaluation mode that applies to the text
 */
public class EvaluationModeExtensionTest
{
	/**
	 * {@code #x}: the value of {@code x}
	 */
	static final class ProbeNode extends AbstractNode
	{
		private final Node	operand;

		ProbeNode(int start, int end, Node operand) {
			super(start, end);
			this.operand = operand;
		}

		@Override
		public List<Node> getChildren() {
			return Collections.singletonList(operand);
		}
	}

	/**
	 * Records the evaluation modes its handler gets and how often it is configured
	 */
	static final class ProbeExtension implements ZenodotExtension
	{
		private final Set<EvaluationMode>	modes			= EnumSet.noneOf(EvaluationMode.class);
		private int							configurations;

		@Override
		public void configure(GrammarBuilder grammar, ResolverBuilder resolver) {
			configurations++;
			grammar.prefix("#", ProbeExtension::parse);
			resolver.handler(ProbeNode.class, this::evaluate);
		}

		private static Node parse(Parser parser, Token token) {
			Node operand = parser.parseExpression(JavaGrammar.MEMBER_ACCESS - 1);
			return new ProbeNode(token.getStart(), Math.max(operand.getEnd(), token.getEnd()), operand);
		}

		private Value evaluate(ProbeNode node, EvaluationContext ctx) {
			modes.add(ctx.getSettings().getEvaluationMode());
			return ctx.evaluateObject(node.operand);
		}

		Set<EvaluationMode> removeModes() {
			Set<EvaluationMode> result = EnumSet.copyOf(modes);
			modes.clear();
			return result;
		}
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testModeOfSettings(EvaluationMode mode) throws ParseException {
		ProbeExtension extension = new ProbeExtension();
		ParserSettings settings = createSettings(mode, extension);
		assertEquals(1, Parsers.createExpressionParser(settings).evaluate("#1", null));
		assertEquals(EnumSet.of(mode), extension.removeModes());

		// evaluation, compilation, report and completion
		String code = "int x = #1; return x;";
		assertEquals(1, Parsers.createCodeParser(settings).evaluate(code, null));
		assertEquals(EnumSet.of(EvaluationMode.STATIC_TYPING), extension.removeModes());
		Parsers.createCodeParser(settings).compile(code, null);
		assertEquals(EnumSet.of(EvaluationMode.STATIC_TYPING), extension.removeModes());
		Parsers.createCodeParser(settings).getConstructs(code, null);
		assertEquals(EnumSet.of(EvaluationMode.STATIC_TYPING), extension.removeModes());
		Parsers.createCodeParser(settings).getCompletions(code, code.length() - 1, null);
		assertEquals(EnumSet.of(EvaluationMode.STATIC_TYPING), extension.removeModes());
	}

	/**
	 * Configuring the extensions is expensive, so parsers with the same settings share the result
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testExtensionIsConfiguredOnce(EvaluationMode mode) throws ParseException {
		ProbeExtension extension = new ProbeExtension();
		ParserSettings settings = createSettings(mode, extension);
		for (int i = 0; i < 3; i++) {
			assertEquals(1, Parsers.createCodeParser(settings).evaluate("return #1;", null));
			assertEquals(1, Parsers.createExpressionParser(settings).evaluate("#1", null));
		}
		assertEquals(1, extension.configurations);
	}

	private static ParserSettings createSettings(EvaluationMode mode, ZenodotExtension extension) {
		return ParserSettingsBuilder.create().evaluationMode(mode).extension(extension).build();
	}
}
