package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.*;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class VariablesTest
{
	@Test
	public void testSetValueChecksType() {
		Variables variables = Variables.create().createVariable("x", 1, false);
		assertThrows(IllegalArgumentException.class, () -> variables.setValue("x", "text"));
		assertEquals(1, variables.getValue("x"));
		variables.setValue("x", 2);
		assertEquals(2, variables.getValue("x"));
	}

	/**
	 * Like other side effects of a script, an assignment remains if the script fails later
	 */
	@Test
	public void testAssignmentRemainsAfterFailure() {
		Variables variables = Variables.create().createVariable("x", 1, false);
		CodeParser parser = Parsers.createExpressionParserBuilder(ParserSettingsBuilder.create().build())
			.variables(variables)
			.createCodeParser();
		assertThrows(EvaluationException.class, () -> parser.evaluate("x = 5; Integer.parseInt(\"a\");"));
		assertEquals(5, variables.getValue("x"));
	}
}
