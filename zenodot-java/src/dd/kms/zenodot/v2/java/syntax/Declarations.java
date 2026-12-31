package dd.kms.zenodot.v2.java.syntax;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.Token;
import dd.kms.zenodot.v2.core.tokens.TokenType;
import dd.kms.zenodot.v2.java.syntax.nodes.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Parses methods and variables with modifiers. Declarations scripts do not support are reported with a single
 * error that says what to write instead, and their bodies are skipped.
 */
final class Declarations
{
	private static final Set<String>			MODIFIERS			= ImmutableSet.of("public", "protected", "private", "static", "final",
		"abstract", "native", "synchronized", "default", "strictfp", "transient", "volatile");

	/**
	 * Modifiers without effect, like in JShell: a script has no class whose members they could restrict. Only
	 * {@code final} has an effect on variables.
	 */
	private static final Set<String>			METHOD_MODIFIERS	= ImmutableSet.of("public", "protected", "private", "static", "final", "strictfp");
	private static final Set<String>			VARIABLE_MODIFIERS	= ImmutableSet.of("public", "protected", "private", "static", "final", "transient", "volatile");

	private static final int					MAX_NUM_MODIFIERS	= 50;

	/**
	 * The keywords that start the declaration of a type, and the error messages. {@code record} is no keyword, and
	 * {@code @interface} consists of two tokens.
	 */
	private static final Map<String, String>	TYPE_DECLARATIONS	= ImmutableMap.of(
		"class",		"Class declarations are not supported. Write the statements and methods directly, without a class.",
		"interface",	"Interface declarations are not supported.",
		"enum",			"Enum declarations are not supported.",
		"record",		"Record declarations are not supported."
	);

	/**
	 * Parses the declaration of a class, an interface, an enum, a record or an annotation, which may start with
	 * modifiers and annotations. Returns {@code null} without consuming anything if there is none.
	 */
	@Nullable
	static Node tryParseTypeDeclaration(Parser parser) {
		int start = parser.peek().getStart();
		Parser.Mark mark = parser.mark();
		skipModifiersAndAnnotations(parser);
		String message;
		if (parser.isAt("@")) {
			parser.next();
			message = parser.isAt("interface") ? "Annotation declarations are not supported." : null;
		} else {
			message = TYPE_DECLARATIONS.get(parser.peek().getText());
		}
		boolean isRecord = parser.isAt("record");
		Token name = null;
		if (message != null) {
			parser.next();
			name = parser.next();
			// "class" may be the prefix of a name that is being typed, and "record" may be a name
			if (!name.is(JavaTokens.IDENTIFIER) || isRecord && !parser.isAt("(") && !parser.isAt("<")) {
				name = null;
			}
		}
		// also discards the errors reported while looking ahead
		parser.reset(mark);
		if (name == null) {
			return null;
		}
		return skipDeclaration(parser, start, name.getEnd(), message);
	}

	/**
	 * Parses a method, or a variable with other modifiers than {@code final}. Returns {@code null} without consuming
	 * anything if there is neither of them.
	 */
	@Nullable
	static Node tryParseMember(Parser parser) {
		int start = parser.peek().getStart();
		Parser.Mark mark = parser.mark();
		List<Token> modifiers = parseModifiers(parser);
		if (parser.isAt("<")) {
			int nameEnd = findGenericMethodName(parser);
			parser.reset(mark);
			return nameEnd < 0 ? null : skipDeclaration(parser, start, nameEnd, "Generic methods are not supported. Use concrete types or Object.");
		}
		TypeNode type = JavaGrammar.tryParseType(parser, true);
		if (type == null || !parser.isAt(JavaTokens.IDENTIFIER)) {
			parser.reset(mark);
			return null;
		}
		int nameEnd = parser.next().getEnd();
		boolean isMethod = isAtMethodParameters(parser, modifiers, type);
		parser.reset(mark);
		if (isMethod) {
			return parser.isAtTopLevel()
				? parseMethod(parser)
				: skipDeclaration(parser, start, nameEnd, "Methods can only be declared at the top level of the script.");
		}
		boolean isLocalVariable = modifiers.stream().allMatch(modifier -> modifier.getText().equals("final"));
		return isLocalVariable ? null : parseVariableWithModifiers(parser);
	}

	/**
	 * Parses the modifiers of a method or a variable. Annotations between them are ignored.
	 */
	private static List<Token> parseModifiers(Parser parser) {
		List<Token> modifiers = new ArrayList<>();
		while (true) {
			if (isAtAnnotation(parser)) {
				skipAnnotation(parser);
			} else if (isAtModifier(parser)) {
				modifiers.add(parser.next());
			} else {
				return modifiers;
			}
		}
	}

	/**
	 * Parses what may precede the type of a local variable or a parameter: {@code final} and annotations, which are ignored
	 *
	 * @return whether the variable is final
	 */
	static boolean parseVariableModifiers(Parser parser) {
		boolean isFinal = false;
		while (true) {
			if (isAtAnnotation(parser)) {
				skipAnnotation(parser);
			} else if (!isFinal && parser.accept("final")) {
				isFinal = true;
			} else {
				return isFinal;
			}
		}
	}

	/**
	 * Returns the end of the name in <code>&lt;T&gt; T name(...)</code>, or -1 if there is no generic method
	 */
	private static int findGenericMethodName(Parser parser) {
		Token previous = parser.next();
		while (!parser.isAtEnd() && !parser.isAt("{") && !parser.isAt(";")) {
			if (parser.isAt("(")) {
				return previous.is(JavaTokens.IDENTIFIER) ? previous.getEnd() : -1;
			}
			previous = parser.next();
		}
		return -1;
	}

	/**
	 * Distinguishes a method from two statements without a semicolon in between, e.g. {@code a} and {@code foo(b)} in
	 * two lines
	 */
	private static boolean isAtMethodParameters(Parser parser, List<Token> modifiers, TypeNode returnType) {
		if (!parser.accept("(")) {
			return false;
		}
		if (!modifiers.isEmpty() || JavaGrammar.isPrimitiveTypeName(returnType)) {
			return true;
		}
		if (parser.accept(")")) {
			return parser.isAt("{") || parser.isAt("throws");
		}
		parseVariableModifiers(parser);
		return JavaGrammar.tryParseType(parser, true) != null && (parser.isAt(JavaTokens.IDENTIFIER) || parser.isAt("..."));
	}

	private static Node parseMethod(Parser parser) {
		int start = parser.peek().getStart();
		checkModifiers(parser, parseModifiers(parser), METHOD_MODIFIERS);
		TypeNode returnType = JavaGrammar.parseType(parser, true);
		NameNode name = toName(parser.next());
		parser.expect("(");
		List<MethodParameterNode> parameters = new ArrayList<>();
		if (!parser.accept(")")) {
			do {
				if (!parameters.isEmpty() && parameters.get(parameters.size() - 1).isVarArgs()) {
					MethodParameterNode previous = parameters.get(parameters.size() - 1);
					parser.reportError(previous.getStart(), previous.getEnd(), "Only the last parameter can have a variable number of arguments");
				}
				parameters.add(parseParameter(parser));
			} while (parser.continueList(",", ")", ";"));
		}
		List<TypeNode> exceptionTypes = new ArrayList<>();
		if (parser.accept("throws")) {
			do {
				exceptionTypes.add(JavaGrammar.parseType(parser, false));
			} while (parser.accept(","));
		}
		BlockNode body;
		if (parser.isAt("{")) {
			body = JavaGrammar.parseBlock(parser);
		} else {
			// don't take the following statements for the body
			parser.reportUnexpected(parser.peek(), "'{'");
			parser.accept(";");
			body = new BlockNode(parser.getPosition(), parser.getPosition(), Collections.emptyList());
		}
		return new MethodDeclarationNode(start, parser.getPosition(), returnType, name, parameters, exceptionTypes, body);
	}

	private static MethodParameterNode parseParameter(Parser parser) {
		int start = parser.peek().getStart();
		boolean isFinal = parseVariableModifiers(parser);
		TypeNode type = JavaGrammar.parseType(parser, true);
		boolean isVarArgs = parser.accept("...");
		NameNode name = toName(parser.expect(JavaTokens.IDENTIFIER, "a parameter name"));
		int additionalDimensions = JavaGrammar.parseDimensions(parser);
		if (additionalDimensions > 0) {
			type = new TypeNode(type.getStart(), type.getEnd(), type.getNameParts(), type.getTypeArguments(), type.getDimensions() + additionalDimensions);
		}
		// an empty name starts at the next token, which may follow after whitespace
		return new MethodParameterNode(start, Math.max(parser.getPosition(), name.getEnd()), isFinal, type, isVarArgs, name);
	}

	private static Node parseVariableWithModifiers(Parser parser) {
		int start = parser.peek().getStart();
		List<Token> modifiers = parseModifiers(parser);
		checkModifiers(parser, modifiers, VARIABLE_MODIFIERS);
		if (!parser.isAtTopLevel()) {
			for (Token modifier : modifiers) {
				if (VARIABLE_MODIFIERS.contains(modifier.getText()) && !modifier.getText().equals("final")) {
					parser.reportError(modifier.getStart(), modifier.getEnd(), "Modifier '" + modifier.getText() + "' is only allowed at the top level of the script");
				}
			}
		}
		boolean isFinal = modifiers.stream().anyMatch(modifier -> modifier.getText().equals("final"));
		TypeNode type = JavaGrammar.parseType(parser, true);
		LocalVariableDeclarationNode declaration = JavaGrammar.parseDeclarators(parser, start, isFinal, type);
		parser.expect(";");
		return new LocalVariableDeclarationNode(start, parser.getPosition(), isFinal, type, declaration.getDeclarators());
	}

	private static void checkModifiers(Parser parser, List<Token> modifiers, Set<String> allowedModifiers) {
		for (Token modifier : modifiers) {
			if (!allowedModifiers.contains(modifier.getText())) {
				parser.reportError(modifier.getStart(), modifier.getEnd(), "Modifier '" + modifier.getText() + "' is not allowed here");
			}
		}
	}

	private static NameNode toName(Token token) {
		return new NameNode(token.getStart(), token.getEnd(), token.getText());
	}

	/**
	 * Reports the declaration {@code start} to {@code nameEnd} with {@code message} and skips the rest of it
	 */
	private static Node skipDeclaration(Parser parser, int start, int nameEnd, String message) {
		parser.reportError(start, nameEnd, message);
		Parser.Mark mark = parser.mark();
		parser.setPosition(nameEnd);
		while (!parser.isAtEnd() && !parser.isAt("{") && !parser.isAt("}") && !parser.isAt(";")) {
			parser.next();
		}
		int headerEnd = parser.getPosition();
		parser.reset(mark);
		parser.setPosition(headerEnd);
		if (parser.isAt("{")) {
			skipBody(parser);
		} else {
			parser.reportUnexpected(parser.peek(), "'{'");
			parser.accept(";");
		}
		return new UnsupportedDeclarationNode(start, parser.getPosition());
	}

	/**
	 * Skips the text from the next token <code>{</code> to the matching <code>}</code>. Errors in between are not
	 * reported.
	 */
	static void skipBody(Parser parser) {
		Parser.Mark mark = parser.mark();
		int depth = 0;
		do {
			Token token = parser.next();
			if (token.getText().equals("{")) {
				depth++;
			} else if (token.getText().equals("}")) {
				depth--;
			}
		} while (depth > 0 && !parser.isAtEnd());
		int end = parser.getPosition();
		parser.reset(mark);
		parser.setPosition(end);
		if (depth > 0) {
			parser.expect("}");
		}
	}

	/**
	 * Skips at most {@link #MAX_NUM_MODIFIERS}, because this look-ahead is repeated for each statement
	 */
	private static void skipModifiersAndAnnotations(Parser parser) {
		for (int i = 0; i < MAX_NUM_MODIFIERS; i++) {
			if (isAtModifier(parser)) {
				parser.next();
				continue;
			}
			if (!isAtAnnotation(parser)) {
				return;
			}
			skipAnnotation(parser);
		}
	}

	/**
	 * Returns false for the declaration of an annotation ({@code @interface})
	 */
	static boolean isAtAnnotation(Parser parser) {
		if (!parser.isAt("@")) {
			return false;
		}
		Parser.Mark mark = parser.mark();
		parser.next();
		boolean isAnnotation = parser.isAt(JavaTokens.IDENTIFIER);
		parser.reset(mark);
		return isAnnotation;
	}

	/**
	 * Skips an annotation with its arguments. Neither its name nor its arguments are checked, because annotations have no effect
	 * in a script.
	 */
	static void skipAnnotation(Parser parser) {
		parser.next();
		do {
			parser.next();
		} while (parser.accept(".") && parser.isAt(JavaTokens.IDENTIFIER));
		if (parser.isAt("(")) {
			skipParentheses(parser);
		}
	}

	private static void skipParentheses(Parser parser) {
		int depth = 0;
		do {
			Token token = parser.next();
			if (token.is(TokenType.END_OF_TEXT)) {
				parser.reportUnexpected(token, "')'");
				return;
			}
			if (token.getText().equals("(")) {
				depth++;
			} else if (token.getText().equals(")")) {
				depth--;
			}
		} while (depth > 0);
	}

	private static boolean isAtModifier(Parser parser) {
		return MODIFIERS.contains(parser.peek().getText());
	}

	/**
	 * Parses {@code package a.b;}, which is reported
	 */
	static Node parsePackage(Parser parser) {
		Parser.Mark mark = parser.mark();
		Token token = parser.next();
		if (!parser.isAt(JavaTokens.IDENTIFIER)) {
			// "package" may be the prefix of a name that is being typed
			parser.reset(mark);
			return JavaGrammar.parseDeclarationOrExpressionStatement(parser);
		}
		int nameEnd;
		do {
			nameEnd = parser.next().getEnd();
		} while (parser.accept(".") && parser.isAt(JavaTokens.IDENTIFIER));
		parser.reportError(token.getStart(), nameEnd, "Package declarations are not supported. Remove the line.");
		parser.accept(";");
		return new UnsupportedDeclarationNode(token.getStart(), parser.getPosition());
	}
}
