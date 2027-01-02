package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.ParserBuilder;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.result.ConstructReport;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.api.tags.ClassMembers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Which accesses belong to the members of a class: the object must be an instance of the class, and the class must have the member
 */
public class ClassMembersTest
{
	/**
	 * Each line contains an entry, a script, whether the check in advance accepts the script, and whether the listener does.
	 */
	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		// inherited method that Item does not override
		"Item#hashCode()        | item.hashCode();                                   | true  | true",
		"Item#hashCode()        | other.hashCode();                                  | false | false",
		"Item#hashCode()        | sub.hashCode();                                    | true  | true",
		// overridden method, called through a super type: only the listener knows the object
		"Item#toString()        | item.toString();                                   | true  | true",
		"Item#toString()        | sub.toString();                                    | true  | true",
		"Item#toString()        | Object o = item; o.toString();                     | false | true",
		"Item#toString()        | String s = \"\" + item;                            | true  | true",
		"Item#toString()        | String s = \"\" + other;                           | false | false",
		// all members
		"Item#*                 | item.rename(\"x\");                                | true  | true",
		"Item#*                 | item.getId();                                      | true  | true",
		"Item#*                 | sub.rename(\"x\"); sub.getId();                    | true  | true",
		"Item#*                 | sub.rename(1);                                     | false | false",
		"Item#*                 | sub.onlyInSub();                                   | false | false",
		"Item#*                 | base.getId();                                      | false | true",
		"Item#*                 | item.name = item.baseField;                        | true  | true",
		"Item#*                 | sub.subField = 1;                                  | false | false",
		"Item#*                 | new Item();                                        | true  | true",
		"Item#*                 | new SubItem();                                     | false | false",
		"Item#*                 | Item.create();                                     | true  | true",
		"Item#*                 | Item.createBase();                                 | false | false",
		"Item#*                 | item.createBase();                                 | false | false",
		"Object#*               | item.hashCode(); item.toString();                  | true  | true",
		"Object#*               | item.getId();                                      | false | false",
		"Base#*                 | item.rename(\"x\");                                | false | false",
		// all methods with a name
		"Item#rename(*)         | item.rename(\"x\"); sub.rename(\"x\");             | true  | true",
		"Item#rename(*)         | sub.rename(1);                                     | false | false",
		"Item#rename(*)         | item.getId();                                      | false | false",
		"Item#new(*)            | new Item(); new Item(\"x\");                       | true  | true",
		"Item#new(*)            | new SubItem();                                     | false | false",
		// a single inherited field
		"Item#baseField         | item.baseField++;                                  | true  | true",
		"Item#baseField         | base.baseField++;                                  | false | true",
		"Item#baseField         | baseOnly.baseField++;                              | false | false",
		// interfaces
		"List#*                 | list.size(); list.isEmpty(); list.toString();      | true  | true",
		"List#*                 | arrayList.size(); arrayList.containsAll(list);     | true  | true",
		"List#*                 | arrayList.trimToSize();                            | false | false",
		"Iterable#*             | arrayList.clear();                                 | false | false",
		"Iterable#*             | for (Object o : arrayList) { }                     | true  | true",
		// the parameter of compareTo() has another type in Enum than in Comparable<State>
		"State#compareTo(*)     | state.compareTo(state);                            | true  | true",
		"Comparable#compareTo(*) | state.compareTo(state);                           | true  | true",
		"State#compareTo(Object) | state.compareTo(state);                           | true  | true",
		// method references and lambdas
		"Item#toString()        | java.util.function.Supplier<String> s = item::toString; s.get(); | false | false",
		"Item#getId()           | java.util.function.Function<Item, Integer> f = Item::getId;      | true  | true"
	})
	public void testMembers(String entry, String script, boolean acceptedInAdvance, boolean acceptedByListener) throws Exception {
		CodeParser parser = createParserBuilder(ParserSettingsBuilder.create().tag(toConstruct(entry), "allowed")).createCodeParser();
		assertEquals(acceptedInAdvance, isAccepted(parser, script), "in advance");
		if (acceptedByListener) {
			parser.evaluate(script);
		} else {
			EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate(script));
			assertInstanceOf(SecurityException.class, e.getCause());
		}
	}

	private static Object toConstruct(String entry) throws Exception {
		Class<?> clazz = Arrays.<Class<?>>asList(Item.class, Base.class, Object.class, List.class, Iterable.class, State.class, Comparable.class).stream().filter(c -> entry.startsWith(c.getSimpleName() + "#")).findFirst().get();
		String member = entry.substring(entry.indexOf('#') + 1);
		return member.equals("*") ? ClassMembers.all(clazz)
			: member.equals("new(*)") ? ClassMembers.constructors(clazz)
			: member.endsWith("(*)") ? ClassMembers.methods(clazz, member.replace("(*)", ""))
			: member.equals("compareTo(Object)") ? ClassMembers.member(clazz, Comparable.class.getMethod("compareTo", Object.class))
			: member.endsWith("()") ? ClassMembers.member(clazz, clazz.getMethod(member.replace("()", "")))
			: ClassMembers.member(clazz, clazz.getField(member));
	}

	private static boolean isAccepted(CodeParser parser, String script) {
		ConstructReport report = parser.getConstructs(script);
		assertTrue(report.isComplete(), report::toString);
		return report.getUses().stream()
			// creating an object is also an access to the class, which is no member
			.filter(use -> use.getKind() != AccessKind.REFERENCE && !(use.getConstruct() instanceof Class))
			.map(ConstructUse::getTags)
			.allMatch(tags -> tags.contains("allowed"));
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testExpressions(EvaluationMode mode) throws Exception {
		ExpressionParser parser = createParserBuilder(ParserSettingsBuilder.create().evaluationMode(mode).tag(ClassMembers.all(List.class), "allowed")).createExpressionParser();
		assertEquals(0, parser.evaluate("arrayList.size()"));
		assertThrows(EvaluationException.class, () -> parser.evaluate("arrayList.trimToSize()"));
	}

	/**
	 * A listener that denies the tag of a method must also deny it if it is called through a super type
	 */
	@Test
	public void testTagOfExecutedMethod() throws Exception {
		CodeParser parser = Parsers.createParserBuilder(ParserSettingsBuilder.create()
			.tag(StringConsumer.class.getMethod("accept", String.class), "forbidden")
			.accessListener(access -> {
				if (access.getTags().contains("forbidden")) {
					throw new SecurityException();
				}
			})
			.build()).variables(createVariables()).createCodeParser();
		assertThrows(EvaluationException.class, () -> parser.evaluate("stringConsumer.accept(\"a\");"));
		assertThrows(EvaluationException.class, () -> parser.evaluate("consumer.accept(\"a\");"));
	}

	/**
	 * {@code StringConsumer} contains {@code accept(Object)}, which the compiler has generated and which calls {@code accept(String)}.
	 * A script cannot call it directly, but with reflection.
	 */
	@ParameterizedTest
	@ValueSource(strings = {
		"stringConsumer.getClass().getMethod(\"accept\", Object.class).invoke(stringConsumer, \"a\");",
		"java.util.function.Consumer<Object> c = stringConsumer::accept; c.accept(\"a\");"
	})
	public void testTagOfBridgedMethod(String script) throws Exception {
		List<String> accesses = new ArrayList<>();
		CodeParser parser = Parsers.createParserBuilder(ParserSettingsBuilder.create()
			.tag(StringConsumer.class.getMethod("accept", String.class), "forbidden")
			.accessListener(access -> {
				if (access.getTags().contains("forbidden")) {
					accesses.add(access.toString());
				}
			})
			.build()).variables(createVariables()).createCodeParser();
		parser.evaluate(script);
		assertFalse(accesses.isEmpty());
	}

	/**
	 * The public methods of {@code StringBuilder} come from a class that is not public
	 */
	@Test
	public void testStringBuilder() throws Exception {
		CodeParser parser = createParserBuilder(ParserSettingsBuilder.create()
			.tag(ClassMembers.constructors(StringBuilder.class), "allowed")
			.tag(ClassMembers.methods(StringBuilder.class, "append"), "allowed")
			.tag(ClassMembers.member(StringBuilder.class, StringBuilder.class.getMethod("length")), "allowed")).createCodeParser();
		String script = "StringBuilder b = new StringBuilder(); b.append(\"abc\"); b.append(1); return b.length();";
		assertTrue(isAccepted(parser, script));
		assertEquals(4, parser.evaluate(script));
	}

	@Test
	public void testInvalidMembers() throws Exception {
		assertThrows(IllegalArgumentException.class, () -> ClassMembers.member(Item.class, SubItem.class.getMethod("onlyInSub")));
		assertThrows(IllegalArgumentException.class, () -> ClassMembers.member(Item.class, Base.class.getMethod("createBase")));
		assertEquals(ClassMembers.all(Item.class), ClassMembers.all(Item.class));
		assertNotEquals(ClassMembers.all(Item.class), ClassMembers.methods(Item.class, "*"));
		assertTrue(ClassMembers.all(Item.class).toString().endsWith("Item#*"));
	}

	private static ParserBuilder createParserBuilder(ParserSettingsBuilder settings) {
		settings.importClasses(Item.class, SubItem.class, Base.class).accessListener(access -> {
			if (!access.getTags().contains("allowed") && !(access.getConstruct() instanceof Class)) {
				throw new SecurityException(access.getConstruct() + " is not allowed");
			}
		});
		return Parsers.createParserBuilder(settings.build()).variables(createVariables());
	}

	private static Variables createVariables() {
		return Variables.create()
			.createVariable("item", Item.class, new Item(), true)
			.createVariable("sub", SubItem.class, new SubItem(), true)
			.createVariable("base", Base.class, new Item(), true)
			.createVariable("baseOnly", Base.class, new Base(), true)
			.createVariable("other", Object.class, new Object(), true)
			.createVariable("state", State.ON, true)
			.createVariable("list", List.class, new ArrayList<>(), true)
			.createVariable("arrayList", ArrayList.class, new ArrayList<>(), true)
			.createVariable("consumer", Consumer.class, new StringConsumer(), true)
			.createVariable("stringConsumer", StringConsumer.class, new StringConsumer(), true);
	}

	public enum State { ON }

	public static class Base
	{
		public int	baseField;

		public int getId() {
			return 1;
		}

		public static Base createBase() {
			return new Base();
		}
	}

	public static class Item extends Base
	{
		public int	name;

		public Item() {}

		public Item(String name) {}

		public void rename(String name) {}

		public static Item create() {
			return new Item();
		}

		@Override
		public String toString() {
			return "item";
		}
	}

	public static class SubItem extends Item
	{
		public int	subField;

		@Override
		public void rename(String name) {}

		public void rename(int name) {}

		public void onlyInSub() {}

		@Override
		public String toString() {
			return "sub";
		}
	}

	public static class StringConsumer implements Consumer<String>
	{
		@Override
		public void accept(String s) {}
	}
}
