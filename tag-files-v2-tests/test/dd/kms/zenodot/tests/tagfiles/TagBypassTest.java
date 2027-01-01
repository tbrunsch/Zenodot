package dd.kms.zenodot.tests.tagfiles;

import dd.kms.zenodot.v2.core.access.UnknownTarget;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.result.ConstructReport;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.types.JavaTypes;
import dd.kms.zenodot.v2.tagfiles.JavaTagFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Scripts that try to call {@code Channel.delete()} without asking the user, and what tags cannot protect against. The user is asked before
 * accesses with the tag "security". Here, the user always refuses.
 */
public class TagBypassTest
{
	private final Channel			channel		= new Channel("a");
	private final List<Channel>		channels	= new ArrayList<>(Arrays.asList(channel));

	@ParameterizedTest
	@ValueSource(strings = {
		"channel.delete();",
		"channels.get(0).delete();",
		"channels.forEach(c -> c.delete());",
		"channels.forEach(Channel::delete);",
		"channels.stream().forEach(Channel::delete);",
		"Runnable r = channel::delete; r.run();",
		"java.util.function.Consumer<Channel> c = Channel::delete; c.andThen(c).accept(channel);",
		"try { channel.delete(); } catch (Throwable t) { } finally { channel.delete(); }",
		"void f(Channel c) { c.delete(); } f(channel);",
		"switch (1) { default -> channel.delete(); }",
		// reflection
		"channel.getClass().getMethod(\"delete\").invoke(channel);",
		"Channel.class.getMethod(\"delete\").invoke(channel);",
		"Class.forName(\"dd.kms.zenodot.tests.tagfiles.Channel\").getMethod(\"delete\").invoke(channel);",
		"new java.beans.Expression(channel, \"delete\", new Object[0]).getValue();",
		"java.lang.invoke.MethodHandles.lookup().findVirtual(Channel.class, \"delete\", java.lang.invoke.MethodType.methodType(void.class)).invokeWithArguments(channel);",
		// a parser without listener
		"dd.kms.zenodot.v2.java.api.Parsers.createCodeParser(dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder.create().build()).evaluate(\"delete();\", channel);"
	})
	public void testBypassFails(String script) throws Exception {
		CodeParser parser = createParser();
		ConstructReport report = parser.getConstructs(script);
		// before the execution, nobody knows which method reflection calls
		assertEquals(!report.getTags().contains(UnknownTarget.TAG), report.isComplete(), report::toString);
		assertTrue(report.getTags().contains("security"), report::toString);
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate(script));
		assertInstanceOf(SecurityException.class, e.getCause());
		assertEquals("a", channel.getName());
	}

	@Test
	public void testReturnedLambda() throws Exception {
		Supplier<?> supplier = (Supplier<?>) createParser().evaluate("java.util.function.Supplier<Integer> s = () -> { channel.delete(); return 1; }; return s;");
		assertThrows(RuntimeException.class, supplier::get);
		assertEquals("a", channel.getName());
	}

	/*
	 * What tags cannot protect against
	 */
	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		// a method of the application that calls the tagged one
		"task.run();                                                                            | []",
		// a library without tags that calls methods by their names. This is only noticed if the host reacts to unknown packages.
		"dd.kms.zenodot.tests.tagfiles.TagBypassTest.OtherLibrary.call(channel, \"delete\");    | [unknown package]"
	})
	public void testUntaggedMethodCallsOthers(String script, String expectedTags) throws Exception {
		CodeParser parser = createParser();
		ConstructReport report = parser.getConstructs(script);
		assertTrue(report.isComplete());
		assertEquals(expectedTags, report.getTags().toString());
		parser.evaluate(script);
		assertNull(channel.getName());
	}

	private CodeParser createParser() throws Exception {
		Variables variables = Variables.create()
			.createVariable("channel", channel, true)
			.createVariable("channels", JavaTypes.parameterized(List.class, Channel.class), channels, true)
			.createVariable("task", Runnable.class, (Runnable) channel::delete, true);
		return Parsers.createParserBuilder(ParserSettingsBuilder.create()
			.importClasses(Channel.class)
			.timeout(Duration.ofSeconds(20))
			.extension(JavaTagFile.jdk())
			.extension(JavaTagFile.zenodot())
			.extension(JavaTagFileTest.load("@tag deleting; security\n@method C#delete(); deleting"))
			.accessListener(access -> {
				if (access.getTags(true).contains("security")) {
					throw new SecurityException("The user has refused the access");
				}
			})
			.build()).variables(variables).createCodeParser();
	}

	/**
	 * Stands for the many libraries on the class path of an application
	 */
	public static class OtherLibrary
	{
		public static Object call(Object object, String method) throws Exception {
			return object.getClass().getMethod(method).invoke(object);
		}
	}
}
