package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.Token;
import dd.kms.zenodot.v2.core.tokens.TokenType;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.ResolverBuilder;
import dd.kms.zenodot.v2.java.api.ZenodotExtension;
import dd.kms.zenodot.v2.java.api.completion.CompletionRatings;
import dd.kms.zenodot.v2.java.api.completion.CompletionRequest;
import dd.kms.zenodot.v2.java.api.completion.SimpleCodeCompletion;
import dd.kms.zenodot.v2.java.api.eval.EvaluationContext;
import dd.kms.zenodot.v2.java.api.eval.Expectation;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.api.matching.TypeMatch;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.result.CodeCompletionType;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.syntax.JavaTokens;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * An extension that completes names in a syntax of its own with a name context of its own. The completion provider
 * of Java names adds nothing for such a context.
 */
public class NameContextExtensionTest
{
	private static final CompletionRequest.NameContext	UNIT	= new CompletionRequest.NameContext("unit");
	private static final List<String>					UNITS	= Arrays.asList("meter", "second");

	/**
	 * {@code unit name;}, where {@code unit} is only a keyword at the start of this statement
	 */
	static final class UnitNode extends AbstractNode
	{
		private final NameNode	name;

		UnitNode(int start, int end, NameNode name) {
			super(start, end);
			this.name = name;
		}

		NameNode getName() {
			return name;
		}

		@Override
		public List<Node> getChildren() {
			return Collections.singletonList(name);
		}
	}

	static final class UnitExtension implements ZenodotExtension
	{
		@Override
		public void configure(GrammarBuilder grammar, ResolverBuilder resolver) {
			grammar.statement(grammar.contextualKeyword("unit"), UnitExtension::parse);
			resolver.handler(UnitNode.class, UnitExtension::evaluate);
			resolver.completionProvider(NameNode.class, UnitExtension::complete);
		}

		@Nullable
		private static Node parse(Parser parser) {
			Token unitToken = parser.next();
			Token nameToken = parser.peek();
			if (!nameToken.is(JavaTokens.IDENTIFIER) && !nameToken.is(TokenType.CARET)) {
				// e.g. "unit = 5;"
				return null;
			}
			NameNode name;
			if (nameToken.is(JavaTokens.IDENTIFIER)) {
				parser.next();
				name = new NameNode(nameToken.getStart(), nameToken.getEnd(), nameToken.getText());
			} else {
				// an empty name at the next token, so that the caret in "unit |" is on it
				parser.reportUnexpected(nameToken, "a unit");
				name = new NameNode(nameToken.getStart(), nameToken.getStart(), "");
			}
			parser.expect(";");
			return new UnitNode(unitToken.getStart(), Math.max(parser.getPosition(), name.getEnd()), name);
		}

		private static Value evaluate(UnitNode node, EvaluationContext ctx) {
			ctx.completeIfTarget(node.getName(), null, Expectation.NONE, UNIT);
			if (!UNITS.contains(node.getName().getName())) {
				throw ctx.error(node.getName(), "Unknown unit '" + node.getName().getName() + "'");
			}
			return Value.VOID;
		}

		private static List<CodeCompletion> complete(NameNode node, CompletionRequest request) {
			if (request.getNameContext() != UNIT) {
				return Collections.emptyList();
			}
			String prefix = request.getTextToComplete();
			return UNITS.stream()
				.filter(unit -> unit.startsWith(prefix))
				.map(unit -> new SimpleCodeCompletion(CodeCompletionType.KEYWORD, unit, request.getInsertionBegin(), request.getInsertionEnd(), CompletionRatings.rate(prefix, unit, TypeMatch.NONE)))
				.collect(Collectors.toList());
		}
	}

	@Test
	public void testOnlyTheExtensionCompletesItsNameContext() throws ParseException {
		assertEquals(Collections.singletonList("meter"), getCompletions("unit me"));
		assertEquals(UNITS, getCompletions("unit "));
		assertEquals(UNITS, getCompletions("unit ^\nint i = 1;"));
	}

	/**
	 * The provider of the extension is asked for Java names as well and adds nothing there
	 */
	@Test
	public void testJavaNamesAreCompletedAsBefore() throws ParseException {
		assertEquals("length()", getCompletions("unit meter; \"abc\".len").get(0));
	}

	@Test
	public void testKeywordRemainsName() throws ParseException {
		CodeParser parser = Parsers.createCodeParser(ParserSettingsBuilder.create().extension(new UnitExtension()).build());
		assertEquals(7, parser.evaluate("unit meter; int unit = 1; unit = unit + 2; unit++; unit second; Function<Integer, Integer> f = unit2 -> unit2 + 3; return f.apply(unit);".replace("Function", "java.util.function.Function")));
		assertEquals(3, parser.evaluate("int unit(int i) { return i; } unit(2); return unit(3);"));
	}

	private static List<String> getCompletions(String code) throws ParseException {
		CodeParser parser = Parsers.createCodeParser(ParserSettingsBuilder.create().extension(new UnitExtension()).build());
		int caretPosition = code.contains("^") ? code.indexOf('^') : code.length();
		return parser.getCompletions(code.replace("^", ""), caretPosition, null).stream()
			.sorted(Parsers.COMPLETION_COMPARATOR)
			.map(CodeCompletion::toString)
			.collect(Collectors.toList());
	}
}
