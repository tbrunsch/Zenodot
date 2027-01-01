package dd.kms.zenodot.tests.scripts.measurement;

import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.tagfiles.JavaTagFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The API for measurement data and its tags. The expected values follow from the data in {@link SampleProject}.
 */
public class MeasurementApiTest
{
	private final Project	project	= SampleProject.create();

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"project.getGroups().size()                                                                               | 3",
		"project.getGroup(\"Vehicle\").getChannel(\"Speed\").getStatistics().getMax()                             | 51.0",
		"project.getGroup(\"Engine\").getChannel(\"Oil temperature\").getStatistics().getQuantile(0.5)            | 57.5",
		"project.getGroup(\"Engine\").getChannel(\"Coolant temperature\").getValues(Unit.CELSIUS)[0]              | 20.0",
		"project.findChannels(c -> c.getProperty(\"input\", Integer.class) > 7)                                   | [Engine speed [rpm], Oil pressure [bar]]",
		"project.findChannels(ChannelFilter.byQuantity(\"speed\").and(c -> c.size() > 10).negate()).size()        | 5",
		"project.getGroup(\"Engine\").groupChannels(c -> c.getUnit().getQuantity()).get(\"temperature\").size()   | 2",
		"project.getGroup(\"Vehicle\").getChannel(\"Battery\").calculate(\"Twice\", v -> 2 * v).getValue(0)       | 25.0",
		"project.getGroup(\"Vehicle\").findChannel(\"Oil\").map(Channel::getName).orElse(\"none\")                | none",
		"project.getGroup(\"Engine\").getChannel(\"Oil pressure\").getTime(3)                                     | 1.5"
	})
	public void testApi(String expression, String expectedResult) throws Exception {
		CodeParser parser = createParser();
		String script = "return " + expression + ";";
		assertEquals("[]", parser.getConstructs(script).getTags().toString());
		assertEquals(expectedResult, parser.evaluate(script).toString());
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"project.getGroups().get(0).delete();",
		"project.findChannels(c -> true).forEach(Channel::delete);",
		"project.export(\"a.csv\");",
		"project.export(\"a.csv\", project.findChannels(c -> true));"
	})
	public void testCriticalAccess(String script) throws Exception {
		EvaluationException e = assertThrows(EvaluationException.class, () -> createParser().evaluate(script));
		assertInstanceOf(SecurityException.class, e.getCause());
		assertEquals(3, project.getGroups().size());
		assertEquals(7, project.findChannels(channel -> true).size());
	}

	@Test
	public void testTagFile() throws Exception {
		assertEquals("[]", MeasurementTags.load().getWarnings().toString());
	}

	private CodeParser createParser() throws Exception {
		return Parsers.createParserBuilder(ParserSettingsBuilder.create()
			.importClasses(Project.class, Group.class, Channel.class, Unit.class, Statistics.class, ChannelFilter.class)
			.extension(JavaTagFile.jdk())
			.extension(JavaTagFile.zenodot())
			.extension(MeasurementTags.load())
			.accessListener(access -> {
				if (access.getTags(true).contains("security")) {
					throw new SecurityException("The user has refused the access");
				}
			})
			.build()).variables(Variables.create().createVariable("project", project, true)).createCodeParser();
	}
}
