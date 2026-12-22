package dd.kms.zenodot.v2.java.syntax;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.grammar.Grammar;
import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.core.grammar.InfixParselet;
import dd.kms.zenodot.v2.core.grammar.PrefixParselet;
import dd.kms.zenodot.v2.core.grammar.StatementParselet;
import dd.kms.zenodot.v2.core.nodes.ErrorNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.operators.OperatorParselets;
import dd.kms.zenodot.v2.core.parselets.ExpressionStatementNode;
import dd.kms.zenodot.v2.core.parselets.LiteralNode;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.core.parselets.ParenthesizedNode;
import dd.kms.zenodot.v2.core.parselets.Parselets;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.Token;
import dd.kms.zenodot.v2.core.tokens.TokenContext;
import dd.kms.zenodot.v2.core.tokens.TokenRule;
import dd.kms.zenodot.v2.core.tokens.TokenRules;
import dd.kms.zenodot.v2.core.tokens.TokenType;
import dd.kms.zenodot.v2.java.syntax.nodes.*;

import java.util.*;
import java.util.stream.Collectors;

/**
 * The grammar of Java 8 expressions and statements (see the concept for the supported subset).<br>
 * <br>
 * Binding powers follow the Java operator precedence. Extensions can add parselets with
 * {@link #builder()} or by modifying the {@link GrammarBuilder} passed to them.
 */
public final class JavaGrammar
{
	public static final int	ASSIGNMENT		= 10;
	public static final int	CONDITIONAL		= 20;
	public static final int	LOGICAL_OR		= 30;
	public static final int	LOGICAL_AND		= 40;
	public static final int	BITWISE_OR		= 50;
	public static final int	BITWISE_XOR		= 60;
	public static final int	BITWISE_AND		= 70;
	public static final int	EQUALITY		= 80;
	public static final int	RELATIONAL		= 90;
	public static final int	SHIFT			= 100;
	public static final int	ADDITIVE		= 110;
	public static final int	MULTIPLICATIVE	= 120;
	public static final int	UNARY			= 130;
	public static final int	POSTFIX			= 140;
	public static final int	MEMBER_ACCESS	= 150;

	public static final Set<String>	PRIMITIVE_TYPES		= ImmutableSet.of("boolean", "byte", "char", "short", "int", "long", "float", "double", "void");
	public static final Set<String>	ASSIGNMENT_OPERATORS	= ImmutableSet.of("=", "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=", "<<=", ">>=", ">>>=");

	/**
	 * Keywords that cannot start an expression. If they appear where an expression or a name is expected,
	 * then they are parsed as a name (with a syntax error) so that code completion works for, e.g., "for"
	 * as prefix of "format".
	 */
	private static final List<String>	OTHER_KEYWORDS	= ImmutableList.of(
		"if", "else", "while", "do", "for", "break", "continue", "return", "throw", "try", "catch", "finally",
		"final", "instanceof", "class", "extends", "super", "abstract", "assert", "case", "const", "default",
		"enum", "goto", "implements", "import", "interface", "native", "package", "private", "protected",
		"public", "static", "strictfp", "switch", "synchronized", "throws", "transient", "volatile"
	);

	private static final Map<Grammar, TokenContext>	TYPE_ARGUMENT_CONTEXTS	= Collections.synchronizedMap(new WeakHashMap<>());

	public static Grammar create() {
		return builder().build();
	}

	/**
	 * Returns a builder initialized with the Java grammar
	 */
	public static GrammarBuilder builder() {
		GrammarBuilder builder = Grammar.builder()
			.trivia(TokenRules.whitespace(), TokenRules.lineComment("//"), TokenRules.blockComment("/*", "*/"))
			.tokens(JavaTokens.identifiers(), JavaTokens.numberLiterals(), JavaTokens.characterLiterals(), JavaTokens.stringLiterals());

		for (String keyword : OTHER_KEYWORDS) {
			builder.prefix(keyword, JavaGrammar::parseKeywordAsName);
		}
		for (String symbol : Arrays.asList("->", "::", ":", ";",",", ")", "]", "{", "}", "|", "?", ">")) {
			builder.symbol(symbol);
		}

		// literals and names
		builder
			.prefix(JavaTokens.NUMBER_LITERAL, Parselets.literal(JavaLiterals::parseNumber))
			.prefix(JavaTokens.CHARACTER_LITERAL, Parselets.literal(JavaLiterals::parseCharacter))
			.prefix(JavaTokens.STRING_LITERAL, Parselets.literal(JavaLiterals::parseString))
			.prefix("true", Parselets.constant(true))
			.prefix("false", Parselets.constant(false))
			.prefix("null", Parselets.constant(null))
			.prefix("this", (parser, token) -> new ThisNode(token.getStart(), token.getEnd()))
			.prefix(JavaTokens.IDENTIFIER, JavaGrammar::parseIdentifier)
			.prefix("(", JavaGrammar::parseParenthesis)
			.prefix("new", JavaGrammar::parseNew);
		for (String primitiveType : PRIMITIVE_TYPES) {
			builder.prefix(primitiveType, JavaGrammar::parsePrimitiveClassLiteral);
		}

		// unary operators
		for (String operator : Arrays.asList("+", "-", "!", "~", "++", "--")) {
			builder.prefix(operator, OperatorParselets.prefix(UNARY));
		}
		builder
			.infix("++", POSTFIX, OperatorParselets.postfix())
			.infix("--", POSTFIX, OperatorParselets.postfix());

		// member access, calls and array access
		builder
			.infix(".", MEMBER_ACCESS, JavaGrammar::parseDot)
			.infix("[", MEMBER_ACCESS, JavaGrammar::parseSquareBracket)
			.infix("::", MEMBER_ACCESS, JavaGrammar::parseMethodReference);

		// binary operators
		addBinaryOperators(builder, MULTIPLICATIVE, "*", "/", "%");
		addBinaryOperators(builder, ADDITIVE, "+", "-");
		addBinaryOperators(builder, SHIFT, "<<", ">>", ">>>");
		addBinaryOperators(builder, RELATIONAL, "<", "<=", ">", ">=");
		addBinaryOperators(builder, EQUALITY, "==", "!=");
		addBinaryOperators(builder, BITWISE_AND, "&");
		addBinaryOperators(builder, BITWISE_XOR, "^");
		addBinaryOperators(builder, BITWISE_OR, "|");
		addBinaryOperators(builder, LOGICAL_AND, "&&");
		addBinaryOperators(builder, LOGICAL_OR, "||");
		builder.infix("instanceof", RELATIONAL, JavaGrammar::parseInstanceOf);
		builder.infix("?", CONDITIONAL, JavaGrammar::parseConditional);
		for (String operator : ASSIGNMENT_OPERATORS) {
			builder.infix(operator, ASSIGNMENT, OperatorParselets.binaryRightAssociative());
		}

		// statements
		builder
			.defaultStatement(JavaGrammar::parseDeclarationOrExpressionStatement)
			.statement("{", JavaGrammar::parseBlock)
			.statement(";", parser -> {
				Token token = parser.next();
				return new EmptyStatementNode(token.getStart(), token.getEnd());
			})
			.statement("final", JavaGrammar::parseDeclarationOrExpressionStatement)
			.statement("if", JavaGrammar::parseIf)
			.statement("while", JavaGrammar::parseWhile)
			.statement("do", JavaGrammar::parseDoWhile)
			.statement("for", JavaGrammar::parseFor)
			.statement("break", parser -> {
				Token token = parser.next();
				parser.expect(";");
				return new BreakNode(token.getStart(), parser.getPosition());
			})
			.statement("continue", parser -> {
				Token token = parser.next();
				parser.expect(";");
				return new ContinueNode(token.getStart(), parser.getPosition());
			})
			.statement("return", parser -> {
				Token token = parser.next();
				Node expression = parser.isAt(";") ? null : parser.parseExpression();
				parser.expect(";");
				return new ReturnNode(token.getStart(), parser.getPosition(), expression);
			})
			.statement("throw", parser -> {
				Token token = parser.next();
				Node expression = parser.parseExpression();
				parser.expect(";");
				return new ThrowNode(token.getStart(), parser.getPosition(), expression);
			})
			.statement("try", JavaGrammar::parseTry)
			.headerStatement("import", JavaGrammar::parseImport);
		return builder;
	}

	private static void addBinaryOperators(GrammarBuilder builder, int bindingPower, String... operators) {
		for (String operator : operators) {
			builder.infix(operator, bindingPower, OperatorParselets.binary());
		}
	}

	/*
	 * Expressions
	 */
	private static Node parseKeywordAsName(Parser parser, Token token) {
		parser.reportError(token.getStart(), token.getEnd(), "Unexpected keyword '" + token.getText() + "'");
		return new NameNode(token.getStart(), token.getEnd(), token.getText());
	}

	private static Node parseIdentifier(Parser parser, Token token) {
		NameNode name = new NameNode(token.getStart(), token.getEnd(), token.getText());
		if (parser.isAt("->")) {
			LambdaParameterNode parameter = new LambdaParameterNode(token.getStart(), token.getEnd(), null, name);
			return parseLambdaBody(parser, token.getStart(), Collections.singletonList(parameter));
		}
		if (parser.accept("(")) {
			List<Node> arguments = Parselets.parseList(parser, ",", ")");
			return new MethodCallNode(token.getStart(), parser.getPosition(), null, name, arguments);
		}
		return name;
	}

	private static Node parseParenthesis(Parser parser, Token token) {
		if (isLambdaAhead(parser)) {
			return parseLambdaWithParentheses(parser, token);
		}
		Parser.Mark mark = parser.mark();
		TypeNode type = tryParseType(parser, true);
		if (type != null && parser.accept(")")) {
			Token next = parser.peek();
			boolean isPrimitiveType = type.getDimensions() == 0 && isPrimitiveTypeName(type);
			boolean isCast;
			if (next.is(TokenType.END_OF_TEXT)) {
				isCast = true;
			} else if (parser.getGrammar().getPrefixParselet(next.getType()) == null) {
				isCast = isPrimitiveType;
			} else {
				isCast = isPrimitiveType || !Arrays.asList("+", "-", "++", "--").contains(next.getText());
			}
			if (isCast) {
				Node operand = parser.parseExpression(UNARY);
				return new CastNode(token.getStart(), Math.max(parser.getPosition(), operand.getEnd()), type, operand);
			}
		}
		parser.reset(mark);
		Node expression = parser.parseExpression();
		parser.expect(")");
		return new ParenthesizedNode(token.getStart(), parser.getPosition(), expression);
	}

	/**
	 * Checks whether the tokens up to the matching closing parenthesis are followed by "->"
	 */
	private static boolean isLambdaAhead(Parser parser) {
		Parser.Mark mark = parser.mark();
		try {
			int depth = 1;
			while (true) {
				Token token = parser.next();
				if (token.is(TokenType.END_OF_TEXT)) {
					return false;
				}
				if (token.getText().equals("(")) {
					depth++;
				} else if (token.getText().equals(")")) {
					if (--depth == 0) {
						return parser.isAt("->");
					}
				} else if (token.getText().equals(";") || token.getText().equals("{") || token.getText().equals("}")) {
					return false;
				}
			}
		} finally {
			parser.reset(mark);
		}
	}

	private static Node parseLambdaWithParentheses(Parser parser, Token openingParenthesis) {
		List<LambdaParameterNode> parameters = new ArrayList<>();
		if (!parser.accept(")")) {
			do {
				int start = parser.peek().getStart();
				Parser.Mark mark = parser.mark();
				parser.accept("final");
				TypeNode type = tryParseType(parser, true);
				if (type == null || !parser.isAt(JavaTokens.IDENTIFIER)) {
					parser.reset(mark);
					type = null;
				}
				Token nameToken = parser.expect(JavaTokens.IDENTIFIER, "a parameter name");
				NameNode name = new NameNode(nameToken.getStart(), nameToken.getEnd(), nameToken.getText());
				parameters.add(new LambdaParameterNode(start, Math.max(start, nameToken.getEnd()), type, name));
			} while (parser.accept(","));
			parser.expect(")");
		}
		return parseLambdaBody(parser, openingParenthesis.getStart(), parameters);
	}

	private static Node parseLambdaBody(Parser parser, int start, List<LambdaParameterNode> parameters) {
		parser.expect("->");
		Node body = parser.isAt("{")
			? parseBlock(parser)
			: parser.parseExpression();
		return new LambdaNode(start, Math.max(parser.getPosition(), body.getEnd()), parameters, body);
	}

	private static Node parseNew(Parser parser, Token token) {
		TypeNode type = parseType(parser, false);
		if (parser.isAt("[")) {
			List<Node> dimensionExpressions = new ArrayList<>();
			int dimensions = 0;
			while (parser.isAt("[")) {
				Parser.Mark mark = parser.mark();
				parser.next();
				if (parser.accept("]")) {
					dimensions++;
					continue;
				}
				if (dimensions > dimensionExpressions.size()) {
					// "new int[][3]" is invalid; stop here and let the caller report an error
					parser.reset(mark);
					break;
				}
				dimensionExpressions.add(parser.parseExpression());
				parser.expect("]");
				dimensions++;
			}
			ArrayInitializerNode initializer = null;
			if (parser.isAt("{")) {
				initializer = parseArrayInitializer(parser);
				if (!dimensionExpressions.isEmpty()) {
					parser.reportError(initializer.getStart(), initializer.getEnd(), "An array initializer cannot be combined with dimension expressions");
				}
			} else if (dimensionExpressions.isEmpty()) {
				parser.reportUnexpected(parser.peek(), "an array dimension or an array initializer");
			}
			return new NewArrayNode(token.getStart(), parser.getPosition(), type, dimensionExpressions, dimensions, initializer);
		}
		Token openingParenthesis = parser.expect("(");
		List<Node> arguments = openingParenthesis.getText().isEmpty()
			? Collections.emptyList()
			: Parselets.parseList(parser, ",", ")");
		return new NewObjectNode(token.getStart(), parser.getPosition(), type, arguments);
	}

	public static ArrayInitializerNode parseArrayInitializer(Parser parser) {
		Token openingBrace = parser.expect("{");
		List<Node> elements = new ArrayList<>();
		while (!parser.isAt("}")) {
			elements.add(parser.isAt("{") ? parseArrayInitializer(parser) : parser.parseExpression());
			if (!parser.accept(",")) {
				break;
			}
		}
		parser.expect("}");
		return new ArrayInitializerNode(openingBrace.getStart(), parser.getPosition(), elements);
	}

	private static Node parsePrimitiveClassLiteral(Parser parser, Token token) {
		NameNode name = new NameNode(token.getStart(), token.getEnd(), token.getText());
		int dimensions = parseDimensions(parser);
		TypeNode type = new TypeNode(token.getStart(), parser.getPosition(), Collections.singletonList(name), Collections.emptyList(), dimensions);
		if (parser.isAt("::")) {
			// method reference, e.g. "int[]::new"; the infix parselet of "::" continues with the type
			return type;
		}
		parser.expect(".");
		return parseClassKeyword(parser, type);
	}

	private static Node parseClassKeyword(Parser parser, TypeNode type) {
		Token classToken = parser.expect("class");
		NameNode classKeyword = new NameNode(classToken.getStart(), classToken.getEnd(), classToken.getText());
		return new ClassLiteralNode(type.getStart(), Math.max(parser.getPosition(), type.getEnd()), type, classKeyword);
	}

	private static Node parseDot(Parser parser, Node left, Token dot, int bindingPower) {
		Token next = parser.peek();
		if (next.getText().equals("class") && !next.is(JavaTokens.IDENTIFIER)) {
			TypeNode type = toTypeNode(left, 0);
			if (type == null) {
				parser.reportError(next.getStart(), next.getEnd(), "Unexpected keyword 'class'");
				type = new TypeNode(left.getStart(), left.getEnd(), Collections.emptyList(), Collections.emptyList(), 0);
			}
			return parseClassKeyword(parser, type);
		}
		NameNode name;
		if (next.is(JavaTokens.IDENTIFIER)) {
			parser.next();
			name = new NameNode(next.getStart(), next.getEnd(), next.getText());
		} else if (isWordKeyword(next)) {
			parser.next();
			parser.reportError(next.getStart(), next.getEnd(), "Unexpected keyword '" + next.getText() + "'");
			name = new NameNode(next.getStart(), next.getEnd(), next.getText());
		} else {
			parser.reportUnexpected(next, "an identifier");
			name = new NameNode(next.getStart(), next.getStart(), "");
		}
		if (parser.accept("(")) {
			List<Node> arguments = Parselets.parseList(parser, ",", ")");
			return new MethodCallNode(left.getStart(), parser.getPosition(), left, name, arguments);
		}
		return new FieldAccessNode(left.getStart(), Math.max(name.getEnd(), dot.getEnd()), left, name);
	}

	/**
	 * Parses the part after "::": a method name or "new". Whether the left side is a type or an expression is
	 * decided by the resolver.
	 */
	private static Node parseMethodReference(Parser parser, Node left, Token doubleColon, int bindingPower) {
		Token next = parser.peek();
		NameNode name;
		boolean isNewKeyword = next.getText().equals(MethodReferenceNode.CONSTRUCTOR_NAME) && !next.is(JavaTokens.IDENTIFIER);
		if (next.is(JavaTokens.IDENTIFIER) || isNewKeyword) {
			parser.next();
			name = new NameNode(next.getStart(), next.getEnd(), next.getText());
		} else if (isWordKeyword(next)) {
			parser.next();
			parser.reportError(next.getStart(), next.getEnd(), "Unexpected keyword '" + next.getText() + "'");
			name = new NameNode(next.getStart(), next.getEnd(), next.getText());
		} else {
			parser.reportUnexpected(next, "a method name or 'new'");
			name = new NameNode(next.getStart(), next.getStart(), "");
		}
		return new MethodReferenceNode(left.getStart(), Math.max(name.getEnd(), doubleColon.getEnd()), left, name);
	}

	private static boolean isWordKeyword(Token token) {
		String text = token.getText();
		return !text.isEmpty() && Character.isJavaIdentifierStart(text.charAt(0)) && !token.is(TokenType.END_OF_TEXT);
	}

	private static Node parseSquareBracket(Parser parser, Node left, Token bracket, int bindingPower) {
		if (parser.accept("]")) {
			// array type in class literal or method reference, e.g. "String[].class" or "String[]::new"
			int dimensions = 1 + parseDimensions(parser);
			TypeNode type = toTypeNode(left, dimensions);
			if (type == null) {
				parser.reportError(bracket.getStart(), parser.getPosition(), "Expected an array index");
				return new ArrayAccessNode(left.getStart(), parser.getPosition(), left, new ErrorNode(bracket.getEnd(), bracket.getEnd(), "Missing array index"));
			}
			TypeNode arrayType = new TypeNode(left.getStart(), parser.getPosition(), type.getNameParts(), type.getTypeArguments(), dimensions);
			if (parser.isAt("::")) {
				// the infix parselet of "::" continues with the type
				return arrayType;
			}
			parser.expect(".");
			return parseClassKeyword(parser, arrayType);
		}
		Node index = parser.parseExpression();
		parser.expect("]");
		return new ArrayAccessNode(left.getStart(), parser.getPosition(), left, index);
	}

	private static Node parseInstanceOf(Parser parser, Node left, Token token, int bindingPower) {
		TypeNode type = parseType(parser, true);
		return new InstanceOfNode(left.getStart(), Math.max(parser.getPosition(), type.getEnd()), left, type);
	}

	private static Node parseConditional(Parser parser, Node condition, Token token, int bindingPower) {
		Node thenExpression = parser.parseExpression();
		parser.expect(":");
		Node elseExpression = parser.parseExpression(bindingPower - 1);
		return new ConditionalNode(condition.getStart(), Math.max(parser.getPosition(), elseExpression.getEnd()), condition, thenExpression, elseExpression);
	}

	/*
	 * Types
	 */

	/**
	 * Converts a (qualified) name into a type node, or returns {@code null} if the node is no name
	 */
	@Nullable
	public static TypeNode toTypeNode(Node node, int dimensions) {
		List<NameNode> nameParts = new ArrayList<>();
		if (!collectNameParts(node, nameParts)) {
			return null;
		}
		return new TypeNode(node.getStart(), node.getEnd(), nameParts, Collections.emptyList(), dimensions);
	}

	private static boolean collectNameParts(Node node, List<NameNode> nameParts) {
		if (node instanceof NameNode) {
			nameParts.add((NameNode) node);
			return true;
		}
		if (node instanceof FieldAccessNode) {
			FieldAccessNode fieldAccess = (FieldAccessNode) node;
			if (!collectNameParts(fieldAccess.getTarget(), nameParts)) {
				return false;
			}
			nameParts.add(fieldAccess.getName());
			return true;
		}
		return false;
	}

	public static boolean isPrimitiveTypeName(TypeNode type) {
		return type.getNameParts().size() == 1 && PRIMITIVE_TYPES.contains(type.getNameParts().get(0).getName());
	}

	/**
	 * Parses a type and reports errors if there is none
	 */
	public static TypeNode parseType(Parser parser, boolean allowDimensions) {
		TypeNode type = parseTypeInternal(parser, false, allowDimensions);
		return Objects.requireNonNull(type);
	}

	/**
	 * Tries to parse a type. Returns {@code null} without reporting errors and without consuming tokens if
	 * there is no type.
	 */
	@Nullable
	public static TypeNode tryParseType(Parser parser, boolean allowDimensions) {
		Parser.Mark mark = parser.mark();
		TypeNode type = parseTypeInternal(parser, true, allowDimensions);
		if (type == null) {
			parser.reset(mark);
		}
		return type;
	}

	@Nullable
	private static TypeNode parseTypeInternal(Parser parser, boolean tentative, boolean allowDimensions) {
		Token first = parser.peek();
		int start = first.getStart();
		List<NameNode> nameParts = new ArrayList<>();
		List<TypeNode> typeArguments = new ArrayList<>();
		if (PRIMITIVE_TYPES.contains(first.getText()) && !first.is(JavaTokens.IDENTIFIER)) {
			parser.next();
			nameParts.add(new NameNode(first.getStart(), first.getEnd(), first.getText()));
		} else if (first.is(JavaTokens.IDENTIFIER)) {
			parser.next();
			nameParts.add(new NameNode(first.getStart(), first.getEnd(), first.getText()));
			while (true) {
				if (parser.isAt("<")) {
					List<TypeNode> arguments = parseTypeArguments(parser, tentative);
					if (arguments == null) {
						return null;
					}
					typeArguments = arguments;
				}
				if (!parser.isAt(".")) {
					break;
				}
				Parser.Mark mark = parser.mark();
				parser.next();
				Token next = parser.peek();
				if (next.is(JavaTokens.IDENTIFIER)) {
					parser.next();
					nameParts.add(new NameNode(next.getStart(), next.getEnd(), next.getText()));
				} else if (tentative || next.getText().equals("class")) {
					parser.reset(mark);
					break;
				} else {
					parser.reportUnexpected(next, "an identifier");
					nameParts.add(new NameNode(next.getStart(), next.getStart(), ""));
					break;
				}
			}
		} else {
			if (tentative) {
				return null;
			}
			parser.reportUnexpected(first, "a type");
			nameParts.add(new NameNode(first.getStart(), first.getStart(), ""));
			return new TypeNode(start, start, nameParts, typeArguments, 0);
		}
		int dimensions = allowDimensions ? parseDimensions(parser) : 0;
		return new TypeNode(start, parser.getPosition(), nameParts, typeArguments, dimensions);
	}

	@Nullable
	private static List<TypeNode> parseTypeArguments(Parser parser, boolean tentative) {
		TokenContext typeArgumentContext = getTypeArgumentContext(parser.getGrammar());
		parser.next();	// '<'
		List<TypeNode> arguments = new ArrayList<>();
		if (parser.peek(typeArgumentContext).getText().equals(">")) {
			// diamond operator
			parser.next(typeArgumentContext);
			return arguments;
		}
		while (true) {
			if (parser.accept("?")) {
				if (parser.accept("extends") || parser.accept("super")) {
					TypeNode bound = parseTypeInternal(parser, tentative, true);
					if (bound == null) {
						return null;
					}
				}
			} else {
				TypeNode argument = parseTypeInternal(parser, tentative, true);
				if (argument == null) {
					return null;
				}
				arguments.add(argument);
			}
			if (!parser.accept(",")) {
				break;
			}
		}
		Token closing = parser.peek(typeArgumentContext);
		if (closing.getText().equals(">")) {
			parser.next(typeArgumentContext);
			return arguments;
		}
		if (tentative) {
			return null;
		}
		parser.reportUnexpected(closing, "'>'");
		return arguments;
	}

	/**
	 * Inside type arguments, "&gt;&gt;" must be read as two tokens "&gt;"
	 */
	private static TokenContext getTypeArgumentContext(Grammar grammar) {
		return TYPE_ARGUMENT_CONTEXTS.computeIfAbsent(grammar, g -> {
			Set<TokenType> excludedTypes = g.getSymbols().entrySet().stream()
				.filter(entry -> entry.getKey().startsWith(">") && entry.getKey().length() > 1)
				.map(Map.Entry::getValue)
				.collect(Collectors.toSet());
			List<TokenRule> rules = g.getTokenContext().getTokenRules().stream()
				.filter(rule -> !excludedTypes.contains(rule.getType()))
				.collect(Collectors.toList());
			return new TokenContext(g.getTokenContext().getTriviaRules(), rules);
		});
	}

	private static int parseDimensions(Parser parser) {
		int dimensions = 0;
		while (parser.isAt("[")) {
			Parser.Mark mark = parser.mark();
			parser.next();
			if (!parser.accept("]")) {
				parser.reset(mark);
				break;
			}
			dimensions++;
		}
		return dimensions;
	}

	/*
	 * Statements
	 */

	/**
	 * Parses an import. A misplaced import is reported, but parsed as well so that the rest of the code is parsed
	 * as usual.
	 */
	private static Node parseImport(Parser parser) {
		Token token = parser.next();
		if (!parser.isInHeader()) {
			parser.reportError(token.getStart(), token.getEnd(), "Imports must be at the start of the script");
		}
		boolean isStatic = parser.accept("static");
		List<NameNode> nameParts = new ArrayList<>();
		nameParts.add(parseImportNamePart(parser, "an identifier"));
		boolean onDemand = false;
		while (parser.accept(".")) {
			if (parser.accept("*")) {
				onDemand = true;
				break;
			}
			nameParts.add(parseImportNamePart(parser, "an identifier or '*'"));
		}
		parser.expect(";");
		int end = Math.max(parser.getPosition(), nameParts.get(nameParts.size() - 1).getEnd());
		return new ImportNode(token.getStart(), end, isStatic, nameParts, onDemand);
	}

	private static NameNode parseImportNamePart(Parser parser, String expectedDescription) {
		Token next = parser.peek();
		if (next.is(JavaTokens.IDENTIFIER)) {
			parser.next();
			return new NameNode(next.getStart(), next.getEnd(), next.getText());
		}
		parser.reportUnexpected(next, expectedDescription);
		return new NameNode(next.getStart(), next.getStart(), "");
	}

	public static BlockNode parseBlock(Parser parser) {
		Token openingBrace = parser.expect("{");
		List<Node> statements = parser.parseStatementsUntil("}");
		parser.expect("}");
		return new BlockNode(openingBrace.getStart(), parser.getPosition(), statements);
	}

	private static Node parseDeclarationOrExpressionStatement(Parser parser) {
		int start = parser.peek().getStart();
		Parser.Mark mark = parser.mark();
		boolean isFinal = parser.accept("final");
		TypeNode type = tryParseType(parser, true);
		if (type != null && parser.isAt(JavaTokens.IDENTIFIER)) {
			Parser.Mark afterType = parser.mark();
			parser.next();
			Token afterName = parser.peek();
			parser.reset(afterType);
			if (isFinal || afterName.is(TokenType.END_OF_TEXT) || Arrays.asList("=", ";", ",", "[").contains(afterName.getText())) {
				LocalVariableDeclarationNode declaration = parseDeclarators(parser, start, isFinal, type);
				parser.expect(";");
				return new LocalVariableDeclarationNode(start, parser.getPosition(), declaration.isFinal(), declaration.getType(), declaration.getDeclarators());
			}
		}
		if (isFinal) {
			TypeNode missingType = parseType(parser, true);
			LocalVariableDeclarationNode declaration = parseDeclarators(parser, start, true, missingType);
			parser.expect(";");
			return declaration;
		}
		parser.reset(mark);
		Node expression = parser.parseExpression();
		parser.expect(";");
		return new ExpressionStatementNode(start, Math.max(start, parser.getPosition()), expression);
	}

	private static LocalVariableDeclarationNode parseDeclarators(Parser parser, int start, boolean isFinal, TypeNode type) {
		List<VariableDeclaratorNode> declarators = new ArrayList<>();
		do {
			Token nameToken = parser.expect(JavaTokens.IDENTIFIER, "a variable name");
			NameNode name = new NameNode(nameToken.getStart(), nameToken.getEnd(), nameToken.getText());
			int additionalDimensions = parseDimensions(parser);
			Node initializer = null;
			if (parser.accept("=")) {
				initializer = parser.isAt("{") ? parseArrayInitializer(parser) : parser.parseExpression();
			}
			int end = initializer != null ? Math.max(initializer.getEnd(), parser.getPosition()) : parser.getPosition();
			declarators.add(new VariableDeclaratorNode(nameToken.getStart(), Math.max(nameToken.getStart(), end), name, additionalDimensions, initializer));
		} while (parser.accept(","));
		return new LocalVariableDeclarationNode(start, parser.getPosition(), isFinal, type, declarators);
	}

	private static Node parseIf(Parser parser) {
		Token token = parser.next();
		Node condition = parseParenthesizedCondition(parser);
		Node thenStatement = parser.parseStatement();
		Node elseStatement = parser.accept("else") ? parser.parseStatement() : null;
		return new IfNode(token.getStart(), parser.getPosition(), condition, thenStatement, elseStatement);
	}

	private static Node parseParenthesizedCondition(Parser parser) {
		parser.expect("(");
		Node condition = parser.parseExpression();
		parser.expect(")");
		return condition;
	}

	private static Node parseWhile(Parser parser) {
		Token token = parser.next();
		Node condition = parseParenthesizedCondition(parser);
		Node body = parser.parseStatement();
		return new WhileNode(token.getStart(), parser.getPosition(), condition, body);
	}

	private static Node parseDoWhile(Parser parser) {
		Token token = parser.next();
		Node body = parser.parseStatement();
		parser.expect("while");
		Node condition = parseParenthesizedCondition(parser);
		parser.expect(";");
		return new DoWhileNode(token.getStart(), parser.getPosition(), body, condition);
	}

	private static Node parseFor(Parser parser) {
		Token token = parser.next();
		parser.expect("(");
		List<Node> initializers = new ArrayList<>();
		if (!parser.isAt(";")) {
			int start = parser.peek().getStart();
			Parser.Mark mark = parser.mark();
			boolean isFinal = parser.accept("final");
			TypeNode type = tryParseType(parser, true);
			if (type != null && parser.isAt(JavaTokens.IDENTIFIER)) {
				Parser.Mark afterType = parser.mark();
				Token nameToken = parser.next();
				if (parser.accept(":")) {
					NameNode name = new NameNode(nameToken.getStart(), nameToken.getEnd(), nameToken.getText());
					Node iterable = parser.parseExpression();
					parser.expect(")");
					Node body = parser.parseStatement();
					return new ForEachNode(token.getStart(), parser.getPosition(), isFinal, type, name, iterable, body);
				}
				parser.reset(afterType);
				initializers.add(parseDeclarators(parser, start, isFinal, type));
			} else {
				parser.reset(mark);
				do {
					Node expression = parser.parseExpression();
					initializers.add(new ExpressionStatementNode(expression.getStart(), expression.getEnd(), expression));
				} while (parser.accept(","));
			}
		}
		parser.expect(";");
		Node condition = parser.isAt(";") ? null : parser.parseExpression();
		parser.expect(";");
		List<Node> updates = new ArrayList<>();
		if (!parser.isAt(")")) {
			do {
				Node expression = parser.parseExpression();
				updates.add(new ExpressionStatementNode(expression.getStart(), expression.getEnd(), expression));
			} while (parser.accept(","));
		}
		parser.expect(")");
		Node body = parser.parseStatement();
		return new ForNode(token.getStart(), parser.getPosition(), initializers, condition, updates, body);
	}

	private static Node parseTry(Parser parser) {
		Token token = parser.next();
		BlockNode body = parseBlock(parser);
		List<CatchClauseNode> catchClauses = new ArrayList<>();
		while (parser.isAt("catch")) {
			Token catchToken = parser.next();
			parser.expect("(");
			parser.accept("final");
			List<TypeNode> types = new ArrayList<>();
			do {
				types.add(parseType(parser, false));
			} while (parser.accept("|"));
			Token nameToken = parser.expect(JavaTokens.IDENTIFIER, "an exception variable name");
			NameNode name = new NameNode(nameToken.getStart(), nameToken.getEnd(), nameToken.getText());
			parser.expect(")");
			BlockNode catchBody = parseBlock(parser);
			catchClauses.add(new CatchClauseNode(catchToken.getStart(), parser.getPosition(), types, name, catchBody));
		}
		BlockNode finallyBlock = parser.accept("finally") ? parseBlock(parser) : null;
		if (catchClauses.isEmpty() && finallyBlock == null) {
			parser.reportUnexpected(parser.peek(), "'catch' or 'finally'");
		}
		return new TryNode(token.getStart(), parser.getPosition(), body, catchClauses, finallyBlock);
	}
}
