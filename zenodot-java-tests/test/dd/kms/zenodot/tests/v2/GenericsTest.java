package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.java.api.*;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.*;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Types of members and elements of generic classes. See the concept, section "Generics".
 */
public class GenericsTest
{
	private static final String		CHANNEL			= JavaTypes.of(Channel.class).getName();
	private static final JavaType	CHANNEL_LIST	= JavaTypes.parameterized(List.class, Channel.class);

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testMembersOfElements(EvaluationMode mode) throws ParseException {
		assertResult(mode, 1.0,		"return getChannels().get(0).getMean();");
		assertResult(mode, 1.0,		"return channels.get(0).mean;");
		assertResult(mode, 3.0,		"return getMap().get(\"b\").getMean();");
		assertResult(mode, 1.0,		"var c = getChannels().get(0); return c.getMean();");
		assertResult(mode, 4.0,		"double s = 0; for (var c : getChannels()) { s += c.getMean(); } return s;");
		assertResult(mode, 4.0,		"double s = 0; for (Map.Entry<String, Channel> e : getMap().entrySet()) { s += e.getValue().getMean(); } return s;");
		assertResult(mode, 4.0,		"double s = 0; for (var e : getMap().entrySet()) { s += e.getValue().getMean(); } return s;");
		assertResult(mode, 1.0,		"return channelArray[0].get(0).getMean();");
		assertResult(mode, 6,		"List<Integer> l = Arrays.asList(1, 2, 3); int s = 0; for (int i = 0; i < l.size(); i++) { s += l.get(i); } return s;");
		assertResult(mode, 2,		"Map<String, Integer> m = new HashMap<>(); m.put(\"a\", 1); m.put(\"a\", m.get(\"a\") + 1); return m.get(\"a\");");
		assertResult(mode, 1.0,		"return ((List<Channel>) getAny()).get(0).getMean();");
		assertResult(mode, "a",		"return new ArrayList<Channel>(getChannels()).get(0).getName();");
		assertResult(mode, 1.0,		"return (true ? getChannels() : new ArrayList<Channel>()).get(0).getMean();");
		assertResult(mode, 1.0,		"double first(List<Channel> l) { return l.get(0).getMean(); } return first(getChannels());");
		assertResult(mode, 1.0,		"List<Channel> all() { return getChannels(); } return all().get(0).getMean();");
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testLambdasAndMethodReferences(EvaluationMode mode) throws ParseException {
		assertResult(mode, 4.0,		"return getChannels().stream().mapToDouble(c -> c.getMean()).sum();");
		assertResult(mode, 4.0,		"return getChannels().stream().mapToDouble(Channel::getMean).sum();");
		assertResult(mode, 1L,		"return getChannels().stream().filter(c -> c.getMean() > 2).count();");
		assertResult(mode, "b",		"List<Channel> l = new ArrayList<>(getChannels()); l.sort((x, y) -> Double.compare(y.getMean(), x.getMean())); return l.get(0).getName();");
		assertResult(mode, 3,		"Function<String, Integer> f = s -> s.length(); return f.apply(\"abc\");");
		// the constant is converted to the type argument
		assertResult(mode, (byte) 1,	"Supplier<Byte> s = () -> 1; Object o = s.get(); return o;");
		assertError(mode, "Function<String, Integer> f = s -> s.trim();",	"Cannot assign a value of type 'java.lang.String' to type 'java.lang.Integer'");
	}

	/**
	 * In expressions, mixed typing uses runtime types. The runtime classes of these collections are not generic, but use the
	 * type variables of an enclosing class or method.
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testRuntimeClassesWithoutTypeParameters(EvaluationMode mode) throws ParseException {
		ExpressionParser parser = createExpressionParser(mode, Variables.create());
		String[] expressions = {
			"getMap().values().stream().mapToDouble(c -> c.getMean()).sum()",
			"getMap().entrySet().stream().mapToDouble(e -> e.getValue().getMean()).sum()",
			"getChannels().stream().filter(c -> c.getMean() > 0).mapToDouble(c -> c.getMean()).sum()",
			"getChannels().stream().skip(0).mapToDouble(c -> c.getMean()).sum()"
		};
		for (String expression : expressions) {
			assertEquals(4.0, parser.evaluate(expression, new TestClass()), expression);
		}
	}

	/**
	 * An interface has the public methods of {@code Object}, too
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testMethodsOfObject(EvaluationMode mode) throws ParseException {
		assertResult(mode, "[1]",	"List<List<Integer>> l = Arrays.asList(Arrays.asList(1)); return l.get(0).toString();");
		assertResult(mode, false,	"Runnable r = () -> { }; List<Runnable> l = Arrays.asList(r); return l.get(0).equals(null);");
		assertResult(mode, true,	"return getChannels().getClass() != null;");
		assertFirstCompletion(mode, "toString()",	"getChannels().toStr");
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testWildcardsAndBounds(EvaluationMode mode) throws ParseException {
		assertResult(mode, 1.0,		"List<? extends Channel> l = getChannels(); return l.get(0).getMean();");
		assertResult(mode, 1.0,		"Map<String, ? extends Channel> m = getMap(); return m.get(\"a\").getMean();");
		// elements of List<? super Channel> are Objects, but its lambdas receive Channels
		assertResult(mode, 1.0,		"Function<? super Channel, Double> f = c -> c.getMean(); return f.apply(getChannels().get(0));");
		// the bound of the class applies if the type argument is unknown
		assertResult(mode, 5,		"NumberBox<?> box = getBox(); return box.get().intValue();");
		assertResult(mode, 5,		"return new NumberBox<>(5).get().intValue();");
		if (mode != EvaluationMode.DYNAMIC_TYPING) {
			assertError(mode, "List<? super Channel> l = getChannels(); return l.get(0).getMean();",	"getMean");
		}
		assertError(mode, "List<? extends Unknown> l = null;",	"Unknown");
	}

	/**
	 * Without type arguments, elements are Objects. They can be assigned to a more specific type, which is checked when
	 * executing.
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testUnknownTypeArguments(EvaluationMode mode) throws ParseException {
		assertResult(mode, 1.0,	"List raw = getChannels(); Channel c = (Channel) raw.get(0); return c.getMean();");
		assertResult(mode, 1.0,	"List<Channel> l = getRawChannels(); return l.get(0).getMean();");
		CodeParser parser = createParser(mode);
		List<Channel> channels = new TestClass().getChannels();
		// the type arguments of "this" are unknown
		assertEquals(1.0,		parser.evaluate("Channel c = get(0); return c.getMean();", channels));
		assertEquals(4.0,		parser.evaluate("double s = 0; for (Channel c : this) { s += c.getMean(); } return s;", channels));
		assertEquals(1.0,		parser.evaluate("List<Channel> l = this; return l.get(0).getMean();", channels));
		if (mode != EvaluationMode.DYNAMIC_TYPING) {
			assertThrows(SemanticException.class, () -> parser.evaluate("return get(0).getMean();", channels));
			assertError(mode, "List raw = getChannels(); return raw.get(0).getMean();",	"getMean");
		}
		// different type arguments are no error
		assertResult(mode, 2,	"List<Object> l = new ArrayList<Channel>(getChannels()); return l.size();");
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testWrongClasses(EvaluationMode mode) {
		assertError(mode, "Integer i = getChannels().get(0);",				"Cannot assign a value of type '" + CHANNEL + "' to type 'java.lang.Integer'");
		assertError(mode, "for (String s : getChannels()) { }",				"Cannot assign elements of type '" + CHANNEL + "' to 'java.lang.String'");
		assertError(mode, "for (void v : getChannels()) { }",				"Variables cannot be of type void");
		assertError(mode, "Map<Integer, Channel> m = getChannels().get(0).getName();",	"to type 'java.util.Map<java.lang.Integer, " + CHANNEL + ">'");
		assertError(mode, "Integer i = getBox();",							"NumberBox<java.lang.Integer>'");
		assertError(mode, "List<int> l = null;",							"Type arguments must not be primitive");
	}

	/**
	 * A list can contain elements that do not match its type argument. Like in Java, the script can read them as
	 * objects, but gets an exception it can catch when using them as elements of the declared type.
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testWrongElements(EvaluationMode mode) throws ParseException {
		String declaration = "List<Integer> l = (List) Arrays.asList(\"text\"); ";
		assertResult(mode, "text",	declaration + "Object o = l.get(0); return o;");
		assertResult(mode, "text1",	declaration + "return \"\" + l.get(0) + 1;");
		assertResult(mode, true,	declaration + "return l.get(0) != null;");
		assertResult(mode, "caught",	catchClassCastException(declaration + "Integer i = l.get(0);"));
		assertResult(mode, "caught",	catchClassCastException(declaration + "for (Integer i : l) { }"));
		if (mode == EvaluationMode.DYNAMIC_TYPING) {
			// the runtime type of the element counts
			assertResult(mode, 4,	declaration + "return l.get(0).length();");
			return;
		}
		String[] uses = {
			"l.get(0).intValue();",
			"int i = l.get(0) + 1;",
			"int i = 1 + l.get(0);",
			"int i = -l.get(0);",
			"boolean b = l.get(0) < 1;",
			"switch (l.get(0)) { case 1: break; }",
			"Supplier<String> s = l.get(0)::toString;",
			"List<int[]> a = (List) l; int i = a.get(0)[0];",
			"List<List<Integer>> a = (List) l; for (Integer i : a.get(0)) { }",
			"List<Boolean> b = (List) l; if (b.get(0)) { }",
			"List<Boolean> b = (List) l; boolean c = !b.get(0);",
			"List<RuntimeException> e = (List) l; throw e.get(0);",
			"List<Channel> c = (List) l; double d = c.get(0).mean;"
		};
		for (String use : uses) {
			assertResult(mode, "caught", catchClassCastException(declaration + use));
		}
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testTypesOfTheHost(EvaluationMode mode) throws ParseException {
		List<Channel> channels = new TestClass().getChannels();
		ExpressionParser parser = createExpressionParser(mode, Variables.create());
		assertEquals(1.0,	parser.compileForType("get(0).getMean()", CHANNEL_LIST).evaluate(channels));
		if (mode != EvaluationMode.DYNAMIC_TYPING) {
			assertThrows(SemanticException.class, () -> parser.compileForType("get(0).getMean()", List.class));
		}
		assertTrue(getCompletions(parser.getCompletionsForType("get(0).getMe", 12, CHANNEL_LIST)).contains("getMean()"));
		assertTrue(parser.getExecutableArgumentInfoForType("get(0).scale(", 13, CHANNEL_LIST).isPresent());

		Variables variables = Variables.create().createVariable("list", CHANNEL_LIST, channels, true);
		assertEquals(1.0,			createExpressionParser(mode, variables).evaluate("list.get(0).getMean()", null));
		assertEquals(CHANNEL_LIST,	variables.getJavaType("list"));
		assertEquals(List.class,	variables.getType("list"));
		assertThrows(IllegalArgumentException.class, () -> variables.createVariable("other", CHANNEL_LIST, "text", true));

		Function<?, ?> function = Parsers.createExpressionParserBuilder(createSettings(mode)).createLambdaParser(Function.class)
			.compileForType("i -> get((int) i).getMean()", CHANNEL_LIST).evaluate(channels);
		assertNotNull(function);
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testCompletion(EvaluationMode mode) throws ParseException {
		assertFirstCompletion(mode, "getMean()",	"getChannels().get(0).getMe");
		assertFirstCompletion(mode, "getMean()",	"for (var c : getChannels()) { c.getMe");
		assertFirstCompletion(mode, "getMean()",	"getChannels().forEach(c -> c.getMe");
	}

	/**
	 * Type variables of methods are not inferred: their values are Objects
	 */
	@Test
	public void testMethodTypeVariablesAreNotInferred() throws ParseException {
		assertError(EvaluationMode.STATIC_TYPING, "return getChannels().stream().map(c -> c.getName()).findFirst().get().length();",	"length");
		assertError(EvaluationMode.STATIC_TYPING, "return Arrays.asList(\"a\").get(0).length();",	"length");
		assertResult(EvaluationMode.STATIC_TYPING, 1, "String s = Arrays.asList(\"a\").get(0); return s.length();");
	}

	private static String catchClassCastException(String code) {
		return "try { " + code + " } catch (ClassCastException e) { return \"caught\"; } return \"no exception\";";
	}

	private static void assertResult(EvaluationMode mode, Object expectedResult, String code) throws ParseException {
		assertEquals(expectedResult, createParser(mode).evaluate(code, new TestClass()), code);
	}

	private static void assertError(EvaluationMode mode, String code, String expectedMessage) {
		SemanticException e = assertThrows(SemanticException.class, () -> createParser(mode).evaluate(code, new TestClass()), code);
		assertTrue(e.getMessage().contains(expectedMessage), e.getMessage());
	}

	private static void assertFirstCompletion(EvaluationMode mode, String expectedCompletion, String code) throws ParseException {
		assertEquals(expectedCompletion, getCompletions(createParser(mode).getCompletions(code, code.length(), new TestClass())).get(0), code);
	}

	private static List<String> getCompletions(List<CodeCompletion> completions) {
		List<String> texts = new ArrayList<>();
		completions.stream().sorted(Parsers.COMPLETION_COMPARATOR).forEach(completion -> texts.add(completion.toString()));
		return texts;
	}

	private static CodeParser createParser(EvaluationMode mode) {
		return Parsers.createCodeParser(createSettings(mode));
	}

	private static ExpressionParser createExpressionParser(EvaluationMode mode, Variables variables) {
		return Parsers.createExpressionParserBuilder(createSettings(mode)).variables(variables).createExpressionParser();
	}

	private static ParserSettings createSettings(EvaluationMode mode) {
		return ParserSettingsBuilder.create()
			.evaluationMode(mode)
			.importPackages(Arrays.asList("java.util", "java.util.function"))
			.importClasses(Arrays.asList(Channel.class, NumberBox.class))
			.build();
	}

	public static class Channel
	{
		private final String	name;
		public final double		mean;

		Channel(String name, double mean) {
			this.name = name;
			this.mean = mean;
		}

		public String getName() {
			return name;
		}

		public double getMean() {
			return mean;
		}

		public double scale(double factor) {
			return factor * mean;
		}
	}

	public static class NumberBox<T extends Number>
	{
		private final T	value;

		public NumberBox(T value) {
			this.value = value;
		}

		public T get() {
			return value;
		}
	}

	public static class TestClass
	{
		public final List<Channel>		channels		= Arrays.asList(new Channel("a", 1), new Channel("b", 3));
		@SuppressWarnings("unchecked")
		public final List<Channel>[]	channelArray	= new List[]{ channels };

		public List<Channel> getChannels() {
			return channels;
		}

		public List getRawChannels() {
			return channels;
		}

		public Object getAny() {
			return channels;
		}

		public NumberBox<Integer> getBox() {
			return new NumberBox<>(5);
		}

		public Map<String, Channel> getMap() {
			Map<String, Channel> map = new TreeMap<>();
			channels.forEach(channel -> map.put(channel.getName(), channel));
			return map;
		}
	}
}
