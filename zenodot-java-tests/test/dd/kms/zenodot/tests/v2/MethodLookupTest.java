package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.CompiledExpression;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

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

	public static class Holder
	{
		public final Object	value;

		Holder(Object value) {
			this.value = value;
		}
	}
}
