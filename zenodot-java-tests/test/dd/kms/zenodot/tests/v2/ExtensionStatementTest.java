package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.tokens.Token;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.syntax.nodes.StatementNode;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A statement of an extension can tell that the execution never continues after it, like Java's {@code throw}
 */
public class ExtensionStatementTest
{
	private static final String	LAMBDA	= "java.util.concurrent.Callable<Integer> c = () -> { STATEMENT }; return c != null;";
	private static final String	PATTERN	= "Object o = \"abc\"; if (!(o instanceof String s)) { STATEMENT } return s.length();";

	@Test
	public void testStatementThatEnds() throws ParseException {
		CodeParser parser = createParser();
		assertEquals(true, parser.evaluate(LAMBDA.replace("STATEMENT", "fail;")));
		assertEquals(true, parser.evaluate(LAMBDA.replace("STATEMENT", "if (true) { fail; } else { return 1; }")));
		assertEquals(3, parser.evaluate(PATTERN.replace("STATEMENT", "fail;")));
		assertThrows(EvaluationException.class, () -> parser.evaluate("fail;"));
	}

	@Test
	public void testOtherStatement() {
		CodeParser parser = createParser();
		assertThrows(SemanticException.class, () -> parser.evaluate(LAMBDA.replace("STATEMENT", "log;")));
		assertThrows(SemanticException.class, () -> parser.evaluate(PATTERN.replace("STATEMENT", "log;")));
	}

	private static CodeParser createParser() {
		return Parsers.createCodeParser(ParserSettingsBuilder.create().extension((grammar, resolver) -> {
			addStatement(grammar, "fail", true);
			addStatement(grammar, "log", false);
			resolver.handler(FailNode.class, (node, ctx) -> {
				if (ctx.isExecution()) {
					throw new IllegalStateException("failed");
				}
				return Value.VOID;
			});
			resolver.handler(LogNode.class, (node, ctx) -> Value.VOID);
		}).build());
	}

	private static void addStatement(GrammarBuilder grammar, String keyword, boolean ends) {
		grammar.statement(keyword, parser -> {
			Token token = parser.next();
			parser.expect(";");
			return ends ? new FailNode(token.getStart(), parser.getPosition()) : new LogNode(token.getStart(), parser.getPosition());
		});
	}

	private static final class FailNode extends AbstractNode implements StatementNode
	{
		FailNode(int start, int end) {
			super(start, end);
		}

		@Override
		public List<Node> getChildren() {
			return Collections.emptyList();
		}

		@Override
		public boolean canCompleteNormally() {
			return false;
		}
	}

	private static final class LogNode extends AbstractNode
	{
		LogNode(int start, int end) {
			super(start, end);
		}

		@Override
		public List<Node> getChildren() {
			return Collections.emptyList();
		}
	}
}
