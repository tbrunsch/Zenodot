package dd.kms.zenodot.v2.java.syntax;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.Token;
import dd.kms.zenodot.v2.core.tokens.TokenType;
import dd.kms.zenodot.v2.java.syntax.nodes.UnsupportedDeclarationNode;

import java.util.Map;
import java.util.Set;

/**
 * Parses declarations that are no local variables. Declarations scripts do not support are reported with a single
 * error that says what to write instead, and their bodies are skipped.
 */
final class Declarations
{
	private static final Set<String>			MODIFIERS			= ImmutableSet.of("public", "protected", "private", "static", "final",
		"abstract", "native", "synchronized", "default", "strictfp", "transient", "volatile");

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
			} else if (parser.getText().startsWith("\"\"\"", token.getStart())) {
				// a text block may contain braces and quotes
				int end = parser.getText().indexOf("\"\"\"", token.getStart() + 3);
				parser.setPosition(end < 0 ? parser.getText().length() : end + 3);
			}
		} while (depth > 0 && !parser.isAtEnd());
		int end = parser.getPosition();
		parser.reset(mark);
		parser.setPosition(end);
		if (depth > 0) {
			parser.expect("}");
		}
	}

	private static void skipModifiersAndAnnotations(Parser parser) {
		while (true) {
			if (isAtModifier(parser)) {
				parser.next();
				continue;
			}
			if (!parser.isAt("@")) {
				return;
			}
			Parser.Mark mark = parser.mark();
			parser.next();
			if (!parser.isAt(JavaTokens.IDENTIFIER)) {
				// "@interface"
				parser.reset(mark);
				return;
			}
			do {
				parser.next();
			} while (parser.accept(".") && parser.isAt(JavaTokens.IDENTIFIER));
			if (parser.isAt("(")) {
				skipParentheses(parser);
			}
		}
	}

	private static void skipParentheses(Parser parser) {
		int depth = 0;
		do {
			Token token = parser.next();
			if (token.is(TokenType.END_OF_TEXT)) {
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
