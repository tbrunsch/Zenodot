package dd.kms.zenodot.tests.v2;

import com.google.common.primitives.Primitives;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.ArgumentList;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.core.parselets.Parselets;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.Token;
import dd.kms.zenodot.v2.core.tokens.TokenType;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.ResolverBuilder;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.SyntaxException;
import dd.kms.zenodot.v2.java.api.ZenodotExtension;
import dd.kms.zenodot.v2.java.api.eval.EvaluationContext;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.common.AccessModifier;
import dd.kms.zenodot.v2.java.syntax.JavaGrammar;
import dd.kms.zenodot.v2.java.syntax.JavaTokens;
import dd.kms.zenodot.v2.java.syntax.nodes.NodeWithArguments;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * The example of the extension guide: the safe navigation operator {@code ?.}. {@code a?.b} is {@code null}
 * if {@code a} is {@code null}, otherwise {@code a.b}.
 */
public class SafeNavigationExtensionTest
{
	/**
	 * Node of {@code target?.name} and {@code target?.name(arguments)}
	 */
	static final class SafeNavigationNode extends AbstractNode implements NodeWithArguments
	{
		private final Node			target;
		private final NameNode		name;
		@Nullable
		private final ArgumentList	argumentList;	// null for a field access

		SafeNavigationNode(int start, int end, Node target, NameNode name, @Nullable ArgumentList argumentList) {
			super(start, end);
			this.target = target;
			this.name = name;
			this.argumentList = argumentList;
		}

		Node getTarget() { return target; }
		NameNode getName() { return name; }

		@Nullable
		List<Node> getArguments() {
			return argumentList == null ? null : argumentList.getArguments();
		}

		@Override
		@Nullable
		public ArgumentList getArgumentList() {
			return argumentList;
		}

		@Override
		public List<Node> getChildren() {
			List<Node> children = new ArrayList<>();
			children.add(target);
			children.add(name);
			if (argumentList != null) {
				children.addAll(argumentList.getArguments());
			}
			return Collections.unmodifiableList(children);
		}
	}

	static final class SafeNavigationExtension implements ZenodotExtension
	{
		@Override
		public void configure(GrammarBuilder grammar, ResolverBuilder resolver) {
			// "?." must not take the "?" of "c ?.5 : 1"
			TokenType safeNavigation = grammar.symbol("?.", Character::isDigit);
			grammar.infix(safeNavigation, JavaGrammar.MEMBER_ACCESS, SafeNavigationExtension::parse);
			resolver.handler(SafeNavigationNode.class, SafeNavigationExtension::evaluate);
		}

		private static Node parse(Parser parser, Node left, Token operator, int bindingPower) {
			Token nameToken = parser.expect(JavaTokens.IDENTIFIER, "an identifier");
			NameNode name = new NameNode(nameToken.getStart(), nameToken.getEnd(), nameToken.getText());
			ArgumentList arguments = parser.accept("(") ? Parselets.parseArgumentList(parser, ",", ")") : null;
			return new SafeNavigationNode(left.getStart(), parser.getPosition(), left, name, arguments);
		}

		private static Value evaluate(SafeNavigationNode node, EvaluationContext ctx) {
			Value target = ctx.evaluateObject(node.getTarget());
			boolean targetIsNull = ctx.isEvaluateValues() && !target.isIndeterminate() && target.getObject() == null;
			// for a null target, the member is only resolved to get the result type
			Value member = targetIsNull
				? ctx.typesOnly().accessMember(node, Value.indeterminate(target.getDeclaredType()), node.getName(), node.getArguments())
				: ctx.accessMember(node, target, node.getName(), node.getArguments());
			if (member.getKind() != Value.Kind.OBJECT) {
				return member;
			}
			// the result may be null, so primitive results are boxed
			JavaType type = member.getDeclaredType();
			JavaType resultType = type.isPrimitive() ? JavaTypes.of(Primitives.wrap(type.toClass())) : type;
			return targetIsNull ? ctx.createValue(null, resultType) : member.withoutSetter().withDeclaredType(resultType);
		}
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testEvaluation(EvaluationMode mode) throws ParseException {
		ExpressionParser parser = createParser(mode);
		TestClass testInstance = new TestClass();
		assertNull(parser.evaluate("missing?.length()", testInstance));
		assertEquals(3, parser.evaluate("text?.length()", testInstance));
		assertEquals("abc", parser.evaluate("child?.text", testInstance));
		assertNull(parser.evaluate("child?.child?.text", testInstance));
		assertNull(parser.evaluate("child?.child?.text?.length()", testInstance));
		// "?" followed by ".5" is still the conditional operator
		assertEquals(0.5, parser.evaluate("true ?.5 : 1.0", testInstance));
	}

	/**
	 * Which parameter an argument belongs to is known because the node implements {@link NodeWithArguments}
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testArgumentInfo(EvaluationMode mode) throws ParseException {
		ExpressionParser parser = createParser(mode);
		String expression = "text?.substring(1, 2)";
		assertEquals(0, parser.getExecutableArgumentInfo(expression, expression.indexOf("1"), new TestClass()).get().getCurrentArgumentIndex());
		assertEquals(1, parser.getExecutableArgumentInfo(expression, expression.indexOf("2"), new TestClass()).get().getCurrentArgumentIndex());
		assertFalse(parser.getExecutableArgumentInfo("text?.length", 8, new TestClass()).isPresent());
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testErrors(EvaluationMode mode) {
		ExpressionParser parser = createParser(mode);
		TestClass testInstance = new TestClass();
		assertThrows(SemanticException.class, () -> parser.evaluate("missing?.unknownMethod()", testInstance));
		assertThrows(SyntaxException.class, () -> parser.evaluate("text?.", testInstance));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testCompletion(EvaluationMode mode) throws ParseException {
		ExpressionParser parser = createParser(mode);
		String expression = "child?.child?.te";
		List<CodeCompletion> completions = new ArrayList<>(parser.getCompletions(expression, expression.length(), new TestClass()));
		completions.sort(Parsers.COMPLETION_COMPARATOR);
		assertEquals("text", completions.get(0).toString());
	}

	private static ExpressionParser createParser(EvaluationMode mode) {
		return Parsers.createExpressionParser(ParserSettingsBuilder.create()
			.evaluationMode(mode)
			.minimumFieldAccessModifier(AccessModifier.PACKAGE_PRIVATE)
			.extension(new SafeNavigationExtension())
			.build());
	}

	static class TestClass
	{
		String		missing	= null;
		String		text	= "abc";
		TestClass	child;

		TestClass() {
			this(1);
		}

		private TestClass(int depth) {
			child = depth > 0 ? new TestClass(depth - 1) : null;
		}
	}
}
