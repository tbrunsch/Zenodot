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

	@Test
	public void testMembersOfElements() throws ParseException {
		assertResult(1.0,		"return getChannels().get(0).getMean();");
		assertResult(1.0,		"return channels.get(0).mean;");
		assertResult(3.0,		"return getMap().get(\"b\").getMean();");
		assertResult(1.0,		"var c = getChannels().get(0); return c.getMean();");
		assertResult(4.0,		"double s = 0; for (var c : getChannels()) { s += c.getMean(); } return s;");
		assertResult(4.0,		"double s = 0; for (Map.Entry<String, Channel> e : getMap().entrySet()) { s += e.getValue().getMean(); } return s;");
		assertResult(4.0,		"double s = 0; for (var e : getMap().entrySet()) { s += e.getValue().getMean(); } return s;");
		assertResult(1.0,		"return channelArray[0].get(0).getMean();");
		assertResult(6,		"List<Integer> l = Arrays.asList(1, 2, 3); int s = 0; for (int i = 0; i < l.size(); i++) { s += l.get(i); } return s;");
		assertResult(2,		"Map<String, Integer> m = new HashMap<>(); m.put(\"a\", 1); m.put(\"a\", m.get(\"a\") + 1); return m.get(\"a\");");
		assertResult(1.0,		"return ((List<Channel>) getAny()).get(0).getMean();");
		assertResult("a",		"return new ArrayList<Channel>(getChannels()).get(0).getName();");
		assertResult(1.0,		"return (true ? getChannels() : new ArrayList<Channel>()).get(0).getMean();");
		assertResult(1.0,		"double first(List<Channel> l) { return l.get(0).getMean(); } return first(getChannels());");
		assertResult(1.0,		"List<Channel> all() { return getChannels(); } return all().get(0).getMean();");
	}

	@Test
	public void testLambdasAndMethodReferences() throws ParseException {
		assertResult(4.0,		"return getChannels().stream().mapToDouble(c -> c.getMean()).sum();");
		assertResult(4.0,		"return getChannels().stream().mapToDouble(Channel::getMean).sum();");
		assertResult(1L,		"return getChannels().stream().filter(c -> c.getMean() > 2).count();");
		assertResult("b",		"List<Channel> l = new ArrayList<>(getChannels()); l.sort((x, y) -> Double.compare(y.getMean(), x.getMean())); return l.get(0).getName();");
		assertResult(3,		"Function<String, Integer> f = s -> s.length(); return f.apply(\"abc\");");
		// the constant is converted to the type argument
		assertResult((byte) 1,	"Supplier<Byte> s = () -> 1; Object o = s.get(); return o;");
		assertError("Function<String, Integer> f = s -> s.trim();",	"Cannot assign a value of type 'java.lang.String' to type 'java.lang.Integer'");
	}

	/**
	 * The analysis does not notice that the lambda returns a wrong type. The execution must not report it as an error of the text, because
	 * side effects may have happened.
	 */
	@Test
	public void testWrongResultOfLambda() throws ParseException {
		String code = "Map<String, Channel> m = Arrays.asList(1).stream().collect(java.util.stream.Collectors.toMap(i -> \"a\", i -> i));";
		EvaluationException e = assertThrows(EvaluationException.class, () -> createParser().evaluate(code, new TestClass()));
		assertInstanceOf(ClassCastException.class, e.getCause());
		assertResult("caught",	"try { " + code + " } catch (ClassCastException e) { return \"caught\"; } return null;");
	}

	/**
	 * The compiler cannot infer the type arguments of a declaration
	 */
	@Test
	public void testDiamondOfDeclaredType() throws ParseException {
		String message = "'<>' is only allowed when an object is created.";
		assertError("List<> l = getChannels();",						message);
		assertError("Map<String, List<>> m = new HashMap<>();",			message);
		assertError("List<> f() { return getChannels(); } f();",		message);
		assertError("Object o = (List<>) getChannels();",				message);
		assertError("Object o = new ArrayList<List<>>();",				message);
		assertResult(0,	"List<Channel> l = new ArrayList<>(); return l.size();");
		assertFirstCompletion("size()",	"List<> l = getChannels(); l.siz");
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
	@Test
	public void testMethodsOfObject() throws ParseException {
		assertResult("[1]",	"List<List<Integer>> l = Arrays.asList(Arrays.asList(1)); return l.get(0).toString();");
		assertResult(false,	"Runnable r = () -> { }; List<Runnable> l = Arrays.asList(r); return l.get(0).equals(null);");
		assertResult(true,	"return getChannels().getClass() != null;");
		assertFirstCompletion("toString()",	"getChannels().toStr");
	}

	@Test
	public void testWildcardsAndBounds() throws ParseException {
		assertResult(1.0,		"List<? extends Channel> l = getChannels(); return l.get(0).getMean();");
		assertResult(1.0,		"Map<String, ? extends Channel> m = getMap(); return m.get(\"a\").getMean();");
		// elements of List<? super Channel> are Objects, but its lambdas receive Channels
		assertResult(1.0,		"Function<? super Channel, Double> f = c -> c.getMean(); return f.apply(getChannels().get(0));");
		// the bound of the class applies if the type argument is unknown
		assertResult(5,		"NumberBox<?> box = getBox(); return box.get().intValue();");
		assertResult(5,		"return new NumberBox<>(5).get().intValue();");
		assertError("List<? super Channel> l = getChannels(); return l.get(0).getMean();",	"getMean");
		assertError("List<? extends Unknown> l = null;",	"Unknown");
	}

	/**
	 * Without type arguments, elements are Objects. They can be assigned to a more specific type, which is checked when
	 * executing.
	 */
	@Test
	public void testUnknownTypeArguments() throws ParseException {
		assertResult(1.0,	"List raw = getChannels(); Channel c = (Channel) raw.get(0); return c.getMean();");
		assertResult(1.0,	"List<Channel> l = getRawChannels(); return l.get(0).getMean();");
		CodeParser parser = createParser();
		List<Channel> channels = new TestClass().getChannels();
		// the type arguments of "this" are unknown
		assertEquals(1.0,		parser.evaluate("Channel c = get(0); return c.getMean();", channels));
		assertEquals(4.0,		parser.evaluate("double s = 0; for (Channel c : this) { s += c.getMean(); } return s;", channels));
		assertEquals(1.0,		parser.evaluate("List<Channel> l = this; return l.get(0).getMean();", channels));
		assertThrows(SemanticException.class, () -> parser.evaluate("return get(0).getMean();", channels));
		assertError("List raw = getChannels(); return raw.get(0).getMean();",	"getMean");
		// different type arguments are no error
		assertResult(2,	"List<Object> l = new ArrayList<Channel>(getChannels()); return l.size();");
	}

	@Test
	public void testWrongClasses() {
		assertError("Integer i = getChannels().get(0);",				"Cannot assign a value of type '" + CHANNEL + "' to type 'java.lang.Integer'");
		assertError("for (String s : getChannels()) { }",				"Cannot assign elements of type '" + CHANNEL + "' to 'java.lang.String'");
		assertError("for (void v : getChannels()) { }",				"Variables cannot be of type void");
		assertError("Map<Integer, Channel> m = getChannels().get(0).getName();",	"to type 'java.util.Map<java.lang.Integer, " + CHANNEL + ">'");
		assertError("Integer i = getBox();",							"NumberBox<java.lang.Integer>'");
		assertError("List<int> l = null;",							"Type arguments must not be primitive");
	}

	/**
	 * A list can contain elements that do not match its type argument. Like in Java, the script can read them as
	 * objects, but gets an exception it can catch when using them as elements of the declared type.
	 */
	@Test
	public void testWrongElements() throws ParseException {
		String declaration = "List<Integer> l = (List) Arrays.asList(\"text\"); ";
		assertResult("text",	declaration + "Object o = l.get(0); return o;");
		assertResult("text1",	declaration + "return \"\" + l.get(0) + 1;");
		assertResult(true,	declaration + "return l.get(0) != null;");
		assertResult("caught",	catchClassCastException(declaration + "Integer i = l.get(0);"));
		assertResult("caught",	catchClassCastException(declaration + "for (Integer i : l) { }"));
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
			assertResult("caught", catchClassCastException(declaration + use));
		}
	}

	/**
	 * In expressions under dynamic typing, the runtime type of the element counts
	 */
	@Test
	public void testWrongElementsUnderDynamicTyping() throws ParseException {
		ExpressionParser parser = createExpressionParser(EvaluationMode.DYNAMIC_TYPING, Variables.create());
		assertEquals(4, parser.evaluate("((List<Integer>) (List) Arrays.asList(\"text\")).get(0).length()", new TestClass()));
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

		Function<?, ?> function = Parsers.createParserBuilder(createSettings(mode)).createLambdaParser(Function.class)
			.compileForType("i -> get((int) i).getMean()", CHANNEL_LIST).evaluate(channels);
		assertNotNull(function);
	}

	@Test
	public void testCompletion() throws ParseException {
		assertFirstCompletion("getMean()",	"getChannels().get(0).getMe");
		assertFirstCompletion("getMean()",	"for (var c : getChannels()) { c.getMe");
		assertFirstCompletion("getMean()",	"getChannels().forEach(c -> c.getMe");
	}

	private static String catchClassCastException(String code) {
		return "try { " + code + " } catch (ClassCastException e) { return \"caught\"; } return \"no exception\";";
	}

	private static void assertResult(Object expectedResult, String code) throws ParseException {
		assertEquals(expectedResult, createParser().evaluate(code, new TestClass()), code);
	}

	private static void assertError(String code, String expectedMessage) {
		SemanticException e = assertThrows(SemanticException.class, () -> createParser().evaluate(code, new TestClass()), code);
		assertTrue(e.getMessage().contains(expectedMessage), e.getMessage());
	}

	private static void assertFirstCompletion(String expectedCompletion, String code) throws ParseException {
		assertEquals(expectedCompletion, getCompletions(createParser().getCompletions(code, code.length(), new TestClass())).get(0), code);
	}

	private static List<String> getCompletions(List<CodeCompletion> completions) {
		List<String> texts = new ArrayList<>();
		completions.stream().sorted(Parsers.COMPLETION_COMPARATOR).forEach(completion -> texts.add(completion.toString()));
		return texts;
	}

	private static CodeParser createParser() {
		return Parsers.createCodeParser(createSettings(EvaluationMode.STATIC_TYPING));
	}

	private static ExpressionParser createExpressionParser(EvaluationMode mode, Variables variables) {
		return Parsers.createParserBuilder(createSettings(mode)).variables(variables).createExpressionParser();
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
