package dd.kms.zenodot.tests.tagfiles;

import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.types.JavaTypes;
import dd.kms.zenodot.v2.tagfiles.AllowList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Scripts that try to call {@code Channel.delete()}, although the tag file does not allow it, and what a tag file cannot protect against
 */
public class AllowListBypassTest
{
	/**
	 * Generous on purpose: whole classes, functional interfaces and all methods of {@code Object}
	 */
	private static final String		FILE		= String.join("\n",
		"C#getName() allowed",
		"C#rename(*) allowed",
		"C#new(*) allowed",
		"CBase#* allowed",
		"java.lang.Object#* allowed",
		"java.lang.Iterable#* allowed",
		"java.lang.Comparable#* allowed",
		"java.lang.Runnable#* allowed",
		"java.util.List#* allowed",
		"java.util.function.Consumer#* allowed",
		"java.lang.String#* allowed");

	private static final AllowList	ALLOW_LIST	= AllowList.forTag("allowed");

	private final Channel			channel		= new Channel("a");
	private final List<Channel>		channels	= new ArrayList<>(Arrays.asList(channel));

	@ParameterizedTest
	@ValueSource(strings = {
		"channel.delete();",
		"channels.get(0).delete();",
		"channels.forEach(c -> c.delete());",
		"channels.forEach(Channel::delete);",
		"Runnable r = channel::delete; r.run();",
		"java.util.function.Consumer<Channel> c = Channel::delete; c.andThen(c).accept(channel);",
		"try { channel.delete(); } catch (Throwable t) { } finally { channel.delete(); }",
		"void f(Channel c) { c.delete(); } f(channel);",
		"switch (1) { default -> channel.delete(); }",
		// reflection: Object.getClass() is allowed, the methods of Class are not
		"channel.getClass().getMethod(\"delete\").invoke(channel);",
		"Channel.class.getMethod(\"delete\").invoke(channel);",
		"Class.forName(\"dd.kms.zenodot.tests.tagfiles.Channel\").getMethod(\"delete\").invoke(channel);",
		"new java.beans.Expression(channel, \"delete\", new Object[0]).getValue();",
		"java.lang.invoke.MethodHandles.lookup();",
		// a parser without allow list
		"dd.kms.zenodot.v2.java.api.Parsers.createCodeParser(dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder.create().build()).evaluate(\"delete();\", channel);",
		// members that only a subclass of an allowed class has
		"((ArrayList<Channel>) channels).trimToSize();",
		"((java.nio.file.Path) path).toFile();",
		"path.getFileSystem();",
		// members of allowed classes that return dangerous objects
		"channels.stream().forEach(Channel::delete);",
		"channels.getClass().getClassLoader();",
		"synchronized (channel) { }"
	})
	public void testBypassFails(String script) throws Exception {
		CodeParser parser = createParser(FILE);
		assertFalse(ALLOW_LIST.check(parser, script).isEmpty());
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate(script));
		assertInstanceOf(SecurityException.class, e.getCause());
		assertEquals("a", channel.getName());
	}

	@Test
	public void testReturnedLambda() throws Exception {
		Supplier<?> supplier = (Supplier<?>) createParser(FILE).evaluate("java.util.function.Supplier<Integer> s = () -> { channel.delete(); return 1; }; return s;");
		assertThrows(RuntimeException.class, supplier::get);
		assertEquals("a", channel.getName());
	}

	/*
	 * What a tag file cannot protect against
	 */

	/**
	 * An allowed method can call others: {@code Runnable.run()} is allowed, and the {@code Runnable} of the application deletes the channel
	 */
	@Test
	public void testAllowedMethodCallsOthers() throws Exception {
		assertAccepted(FILE, "task.run();");
		assertNull(channel.getName());
	}

	/**
	 * {@code String.format} calls {@code toString()} of the channel, which is not allowed
	 */
	@Test
	public void testIndirectToString() throws Exception {
		String file = "java.lang.String#* allowed";
		assertFalse(ALLOW_LIST.check(createParser(file), "channel.toString();").isEmpty());
		assertAccepted(file, "String.format(\"%s\", channel);");
	}

	/**
	 * {@code Channel#*} also allows what {@code Channel} inherits
	 */
	@Test
	public void testInheritedMembers() throws Exception {
		assertAccepted("C#* allowed", "channel.id = 5;");
		assertEquals(5, channel.id);
	}

	/**
	 * An entry for a field allows writing it, an entry for a method that returns an array changing the elements
	 */
	@Test
	public void testWriting() throws Exception {
		assertAccepted("C#unit allowed", "channel.unit = \"V\";");
		assertEquals("V", channel.unit);
		assertAccepted("CBase#getData() allowed", "channel.getData()[0] = 7;");
		assertEquals(7, channel.getData()[0]);
	}

	private void assertAccepted(String file, String script) throws Exception {
		CodeParser parser = createParser(file);
		assertEquals("[]", ALLOW_LIST.check(parser, script).toString());
		parser.evaluate(script);
	}

	private CodeParser createParser(String file) throws Exception {
		Variables variables = Variables.create()
			.createVariable("channel", channel, true)
			.createVariable("channels", JavaTypes.parameterized(List.class, Channel.class), channels, true)
			.createVariable("path", java.nio.file.Paths.get("a.txt"), true)
			.createVariable("task", Runnable.class, (Runnable) channel::delete, true);
		return Parsers.createParserBuilder(ParserSettingsBuilder.create()
			.importClasses(Channel.class, ChannelBase.class, ArrayList.class)
			.timeout(Duration.ofSeconds(20))
			.extension(JavaTagFileTest.load(file))
			.extension(ALLOW_LIST)
			.build()).variables(variables).createCodeParser();
	}
}
