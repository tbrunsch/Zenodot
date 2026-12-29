package dd.kms.zenodot.v2.core;

import dd.kms.zenodot.v2.core.grammar.Grammar;
import dd.kms.zenodot.v2.core.parselets.ArgumentList;
import dd.kms.zenodot.v2.core.parselets.Parselets;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.StandardTokens;
import dd.kms.zenodot.v2.core.tokens.TokenRules;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ArgumentListTest
{
	private static final Grammar	GRAMMAR	= Grammar.builder()
		.trivia(TokenRules.whitespace(), TokenRules.blockComment("/*", "*/"))
		.tokens(StandardTokens.identifiers())
		.prefix(StandardTokens.IDENTIFIER, Parselets.name())
		.prefix("(", Parselets.parentheses(")"))
		.infix("(", 50, Parselets.call(",", ")"))
		.defaultStatement(Parselets.expressionStatement(";"))
		.build();

	/**
	 * {@code ^} marks the position
	 */
	@ParameterizedTest
	@CsvSource(delimiter = '#', value = {
		"^(a, b)#			-1",
		"(^a, b)#			0",
		"(a^, b)#			0",
		"(a,^ b)#			1",
		"(a, b^)#			1",
		"(a, b)^#			-1",
		"(^)#				0",
		"()^#				-1",
		"(a /*,*/ ^, b)#	0",
		"((a), (b^))#		1",
		// the closing bracket is missing
		"(a, b ^#			1",
		"((a)^#				0",
		"((a) ^; b#			0",
		"(a, ^#				1",
		// the parser skips 'b'
		"(a b^, c)#			0",
		"(a b, ^c)#			1"
	})
	void testArgumentIndex(String textWithPosition, int expectedIndex) {
		int position = textWithPosition.indexOf('^');
		Parser parser = new Parser(GRAMMAR, textWithPosition.replace("^", ""));
		parser.expect("(");
		ArgumentList argumentList = Parselets.parseArgumentList(parser, ",", ")", ";");
		assertEquals(expectedIndex, argumentList.getArgumentIndex(position));
	}
}
