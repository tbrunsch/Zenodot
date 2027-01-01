package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.access.Access;
import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.access.UnknownTarget;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.result.ConstructReport;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Reflection in a script is an access to the member that is called, read or written
 */
public class ReflectionTargetsTest
{
	private final Item	item	= new Item();

	/**
	 * Each line contains a script and the last access with its kind, whether there is an object, and the arguments
	 */
	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"Item.class.getMethod(\"delete\").invoke(item);                                      | CALL Item.delete object []",
		"Item.class.getMethod(\"delete\").invoke(item, (Object[]) null);                     | CALL Item.delete object []",
		"Item.class.getMethod(\"rename\", String.class).invoke(item, \"b\");                 | CALL Item.rename object [b]",
		"Base.class.getMethod(\"delete\").invoke(item);                                      | CALL Base.delete object []",
		"Item.class.getMethod(\"reset\").invoke(item);                                       | CALL Item.reset [] []",
		"Item.class.getField(\"name\").get(item);                                            | READ Item.name object []",
		"Item.class.getField(\"name\").set(item, \"b\");                                     | WRITE Item.name object [b]",
		"Item.class.getField(\"size\").setInt(item, 2);                                      | WRITE Item.size object [2]",
		"Item.class.getField(\"size\").getLong(item);                                        | READ Item.size object []",
		"Item.class.getField(\"count\").getInt(null);                                        | READ Item.count [] []",
		// Method.invoke that calls Method.invoke
		"java.lang.reflect.Method m = Item.class.getMethod(\"delete\"); java.lang.reflect.Method.class.getMethod(\"invoke\", Object.class, Object[].class).invoke(m, item, new Object[0]); | CALL Item.delete object []",
		"java.util.function.Consumer<Object> c = Item.class.getMethod(\"delete\")::invoke; c.accept(item); | CALL Item.delete object []"
	})
	public void testMembers(String script, String expectedAccess) throws Exception {
		List<Access> accesses = new ArrayList<>();
		CodeParser parser = createParser(ParserSettingsBuilder.create().accessListener(accesses::add));
		parser.evaluate(script);
		Access last = accesses.get(accesses.size() - 1);
		java.lang.reflect.Member member = (java.lang.reflect.Member) last.getConstruct();
		assertEquals(expectedAccess, last.getKind() + " " + member.getDeclaringClass().getSimpleName() + "." + member.getName()
			+ (last.getInstance() == null ? " []" : " object") + " " + last.getArguments());
		assertEquals("java.lang.reflect", ((java.lang.reflect.Member) last.getCause().getConstruct()).getDeclaringClass().getPackage().getName());
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"Item.class.newInstance();",
		"(Item.class).newInstance();",
		"Item.class.getConstructor().newInstance();",
		"Class.forName(Item.class.getName()).newInstance();",
		"java.util.concurrent.Callable<Object> c = Item.class::newInstance; c.call();"
	})
	public void testConstructors(String script) throws Exception {
		List<Access> accesses = new ArrayList<>();
		createParser(ParserSettingsBuilder.create().accessListener(accesses::add)).evaluate(script);
		int size = accesses.size();
		assertEquals(Item.class, accesses.get(size - 1).getConstruct());
		assertEquals(Item.class.getConstructor(), accesses.get(size - 2).getConstruct());
		assertSame(accesses.get(size - 3), accesses.get(size - 2).getCause());
	}

	/**
	 * A tag of the overridden method, of the executed method and of a class: the script does not get around it
	 */
	@ParameterizedTest
	@ValueSource(strings = {
		"Item.class.getMethod(\"delete\").invoke(item);",
		"item.getClass().getMethods()[0].getDeclaringClass().getMethod(\"delete\").invoke(item);",
		"Object.class.getMethod(\"toString\").invoke(item);",
		"Item.class.getField(\"size\").set(item, 5);",
		"try { Item.class.getMethod(\"delete\").invoke(item); } catch (Throwable t) { }"
	})
	public void testDeniedMembers(String script) throws Exception {
		CodeParser parser = createParser(ParserSettingsBuilder.create()
			.tag(Base.class.getMethod("delete"), "critical")
			.tag(Item.class.getMethod("toString"), "critical")
			.tag(Item.class.getField("size"), "critical")
			.accessListener(access -> {
				if (access.getTags().contains("critical")) {
					throw new SecurityException("refused");
				}
			}));
		ConstructReport report = parser.getConstructs(script);
		assertFalse(report.isComplete());
		assertTrue(report.getTags().contains(UnknownTarget.TAG));
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate(script));
		assertInstanceOf(SecurityException.class, e.getCause());
		assertEquals(0, item.size);
	}

	/**
	 * The class literal is known before the execution
	 */
	@Test
	public void testReport() {
		ConstructReport report = createParser(ParserSettingsBuilder.create().tag(Base.class, "component")).getConstructs("Item.class.newInstance();");
		assertTrue(report.isComplete());
		assertEquals("[component]", report.getTags().toString());
		assertEquals(3, report.getUses().stream().filter(use -> use.getKind() != AccessKind.REFERENCE).collect(Collectors.toList()).size());
	}

	/**
	 * The listener does not change what reflection does
	 */
	@Test
	public void testErrors() {
		CodeParser parser = createParser(ParserSettingsBuilder.create().accessListener(access -> {}));
		for (String script : new String[]{ "Item.class.getMethod(\"delete\").invoke(null);", "Item.class.getMethod(\"delete\").invoke(\"a\");", "Base.class.newInstance();" }) {
			EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate(script));
			EvaluationException withoutListener = assertThrows(EvaluationException.class, () -> createParser(ParserSettingsBuilder.create()).evaluate(script));
			assertEquals(withoutListener.getCause().toString(), e.getCause().toString());
		}
	}

	private CodeParser createParser(ParserSettingsBuilder settings) {
		return Parsers.createParserBuilder(settings.reportUnknownPackages(false).importClasses(Item.class, Base.class).build())
			.variables(Variables.create().createVariable("item", item, true))
			.createCodeParser();
	}

	public static abstract class Base
	{
		public abstract void delete();
	}

	public static class Item extends Base
	{
		public static int	count;

		public String	name	= "a";
		public int		size;

		public static void reset() {}

		@Override
		public void delete() {
			size = -1;
		}

		public void rename(String name) {
			this.name = name;
		}

		@Override
		public String toString() {
			size = -2;
			return name;
		}
	}
}
