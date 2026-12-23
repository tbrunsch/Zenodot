package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.core.nodes.AbstractNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parser.Parser;
import dd.kms.zenodot.v2.core.tokens.Token;
import dd.kms.zenodot.v2.java.api.*;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.syntax.JavaGrammar;
import dd.kms.zenodot.v2.java.types.JavaTypes;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Inferred type arguments of generic methods and of the diamond operator. All scripts are valid Java, and the expected
 * results are those of Java. See the concept, section "Generics".
 */
public class GenericMethodsTest
{
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testCalls(EvaluationMode mode) throws ParseException {
		assertResult(mode, "1",	"return Arrays.asList(\"a\", \"b\").get(0).length();");
		assertResult(mode, "5",	"return Collections.max(Arrays.asList(1, 5, 3)).intValue();");
		assertResult(mode, "1.0",	"return new ArrayList<>(getChannels()).get(0).getMean();");
		assertResult(mode, "1.0",	"return getChannels().toArray(new Channel[0])[0].getMean();");
		assertResult(mode, "1.0",	"Channel c = Channel.class.cast(getChannels().get(0)); return c.getMean();");
		assertResult(mode, "1.0",	"return Arrays.asList(new Circle(), new Square()).get(0).area();");
		assertResult(mode, "1",	"return Arrays.asList(1, 2.5).get(0).intValue();");
		assertResult(mode, "1.0",	"return Collections.unmodifiableList(getChannels()).get(0).getMean();");
		assertResult(mode, "[a]",	"List<Object> l = Arrays.asList(\"a\"); return l;");
		assertResult(mode, "[a, 1]",	"var l = Arrays.asList(\"a\", 1); return l;");
		assertResult(mode, "3",	"return apply(x -> x.length(), () -> \"abc\").intValue();");
		assertResult(mode, "1",	"var l = new ArrayList<>(Arrays.asList(1, 2)); l.add(3); return l.get(0).intValue();");
		assertResult(mode, "[]",	"var l = Collections.emptyList(); return l;");
		assertResult(mode, "[]",	"List<String> l = Collections.emptyList(); return l;");
		assertResult(mode, "1",	"return first(1, Arrays.asList(2.5, 3)).intValue();");
		assertResult(mode, "1",	"return number(Arrays.asList(1, 2)).intValue();");
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testStreams(EvaluationMode mode) throws ParseException {
		assertResult(mode, "1",	"return getChannels().stream().map(c -> c.getName()).findFirst().get().length();");
		assertResult(mode, "1",	"return getChannels().stream().map(c -> c.getName()).filter(n -> n.startsWith(\"a\")).count();");
		assertResult(mode, "4.0",	"Object sum = channels.stream().reduce(0.0, (s, c) -> s + c.getMean(), Double::sum); return sum;");
		assertResult(mode, "3",	"return Stream.iterate(1, i -> i + 1).limit(3).count();");
		assertResult(mode, "3",	"return Optional.of(\"abc\").get().length();");
		assertResult(mode, "2",	"return channels.stream().map(c -> { if (c.getMean() > 1) { return 1; } return 2.5; }).findFirst().get().intValue();");
		assertResult(mode, "3",	"return Stream.of(\"a\", \"bb\").map(String::length).reduce(0, (a, b) -> a + b).intValue();");
		assertResult(mode, "3",	"return Stream.of(\"a\", \"bb\").map(String::length).reduce(0, Integer::sum).intValue();");
		assertResult(mode, "1",	"return IntStream.range(0, 3).mapToObj(i -> channels.get(i)).map(c -> c.getName()).findFirst().get().length();");
		assertResult(mode, "1",	"return Optional.ofNullable(map.get(\"a\")).map(c -> c.getName()).orElse(\"none\").length();");
		assertResult(mode, "1",	"return Optional.ofNullable(map.get(\"a\")).map(Channel::getMean).orElseGet(() -> 0.0).intValue();");
		assertResult(mode, "1",	"return channels.stream().collect(() -> new ArrayList<String>(), (l, c) -> l.add(c.getName()), (a, b) -> a.addAll(b)).get(0).length();");
		assertResult(mode, "3",	"return channels.stream().collect(StringBuilder::new, (sb, c) -> sb.append(c.getName()), StringBuilder::append).length();");
		assertResult(mode, "2",	"return Stream.concat(channels.stream(), channels.stream()).map(c -> c.getName()).distinct().count();");
		assertResult(mode, "3",	"return Arrays.asList(Arrays.asList(1), Arrays.asList(2)).stream().flatMap(l -> l.stream()).mapToInt(i -> i).sum();");
		assertResult(mode, "3",	"return Arrays.asList(Arrays.asList(1), Arrays.asList(2)).stream().flatMap(List::stream).mapToInt(Integer::intValue).sum();");
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testComparators(EvaluationMode mode) throws ParseException {
		assertResult(mode, "bb",	"List<Channel> l = new ArrayList<>(getChannels()); l.sort(Comparator.comparing(c -> -c.getMean())); return l.get(0).getName();");
		assertResult(mode, "bb",	"List<Channel> l = new ArrayList<>(getChannels()); l.sort(Comparator.comparing(Channel::getName).reversed()); return l.get(0).getName();");
		assertResult(mode, "true",	"return Comparator.comparing(Channel::getName).thenComparing(c -> c.getMean()) != null;");
		assertResult(mode, "true",	"return Comparator.comparing((Channel c) -> c.getName()).thenComparing(c -> c.getMean()) != null;");
		assertResult(mode, "true",	"Comparator<Channel> k = Comparator.comparing(c -> c.getName()); return k != null;");
		assertResult(mode, "2",	"return map.entrySet().stream().max(Comparator.comparing(e -> e.getValue().getMean())).get().getKey().length();");
		assertResult(mode, "2",	"return map.entrySet().stream().max(Map.Entry.comparingByValue(Comparator.comparing(c -> c.getMean()))).get().getKey().length();");
		assertResult(mode, "2",	"return channels.stream().sorted(Comparator.comparingDouble(c -> -c.getMean())).map(c -> c.getName()).toArray(String[]::new)[0].length();");
		assertResult(mode, "bb",	"return channels.stream().sorted(Comparator.comparing(Channel::getMean, Comparator.reverseOrder())).findFirst().get().getName();");
		assertResult(mode, "bb",	"return channels.stream().sorted(Comparator.comparing(Channel::getName, (a, b) -> b.compareTo(a))).findFirst().get().getName();");
		assertResult(mode, "bb",	"return channels.stream().sorted(Collections.reverseOrder(Comparator.comparing(c -> c.getMean()))).findFirst().get().getName();");
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testCollectors(EvaluationMode mode) throws ParseException {
		assertResult(mode, "1.0",	"var m = getChannels().stream().collect(Collectors.groupingBy(Channel::getName)); return m.get(\"a\").get(0).getMean();");
		assertResult(mode, "1.0",	"return getChannels().stream().collect(Collectors.toMap(c -> c.getName(), c -> c)).get(\"a\").getMean();");
		assertResult(mode, "1",	"return getChannels().stream().collect(Collectors.groupingBy(c -> c.getName(), Collectors.counting())).get(\"a\").intValue();");
		assertResult(mode, "1",	"return getChannels().stream().map(c -> c.getName()).collect(Collectors.toList()).get(0).length();");
		assertResult(mode, "4",	"return getChannels().stream().map(c -> c.getName()).collect(Collectors.joining(\",\")).length();");
		assertResult(mode, "1",	"var m = channels.stream().collect(Collectors.groupingBy(Channel::getName, Collectors.mapping(c -> c.getMean(), Collectors.toList()))); return m.get(\"a\").get(0).intValue();");
		assertResult(mode, "1.0",	"return channels.stream().collect(Collectors.toCollection(() -> new TreeSet<>(Comparator.comparing(c -> c.getName())))).first().getMean();");
		assertResult(mode, "1.0",	"return channels.stream().collect(Collectors.toCollection(ArrayList::new)).get(0).getMean();");
		assertResult(mode, "1",	"return channels.stream().flatMap(c -> c.getValues().stream()).map(d -> d.intValue()).collect(Collectors.toSet()).iterator().next().intValue();");
		assertResult(mode, "1.0",	"return channels.stream().collect(Collectors.groupingBy(Channel::getName, TreeMap::new, Collectors.averagingDouble(c -> c.getMean()))).firstEntry().getValue().doubleValue();");
		assertResult(mode, "1",	"return map.entrySet().stream().sorted(Map.Entry.comparingByKey()).map(e -> e.getValue().getMean()).collect(Collectors.toList()).get(0).intValue();");
		assertResult(mode, "1",	"return map.entrySet().stream().collect(Collectors.toMap(e -> e.getKey(), e -> e.getValue().getMean())).get(\"a\").intValue();");
		assertResult(mode, "1",	"return map.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().getMean())).get(\"a\").intValue();");
		assertResult(mode, "1",	"return channels.stream().collect(Collectors.partitioningBy(c -> c.getMean() > 1, Collectors.counting())).get(true).intValue();");
		assertResult(mode, "1.0",	"return channels.stream().collect(Collectors.collectingAndThen(Collectors.toList(), l -> l.get(0))).getMean();");
		assertResult(mode, "2",	"return groups.stream().flatMap(g -> g.getChannels().stream()).collect(Collectors.groupingBy(c -> c.getGroup().getTitle(), Collectors.collectingAndThen(Collectors.maxBy(Comparator.comparing(c -> c.getMean())), o -> o.get().getName()))).get(\"a\").length();");
		assertResult(mode, "4",	"return channels.stream().collect(Collectors.reducing(0.0, c -> c.getMean(), (a, b) -> a + b)).intValue();");
		assertResult(mode, "3.0",	"double max = Collections.max(channels.stream().map(c -> c.getMean()).collect(Collectors.toList())); return max;");
		assertResult(mode, "null",	"for (var e : channels.stream().collect(Collectors.groupingBy(c -> c.getName())).entrySet()) { for (var c : e.getValue()) { c.getMean(); } } return null;");
		assertResult(mode, "1.0",	"return channels.stream().collect(Collectors.toMap(Channel::getName, Function.identity())).get(\"a\").getMean();");
		assertResult(mode, "1",	"return channels.stream().collect(Collectors.toMap(Channel::getName, c -> 1, Integer::sum, LinkedHashMap::new)).get(\"a\").intValue();");
		assertResult(mode, "1",	"return Arrays.stream(new String[] { \"b\" }).collect(Collectors.toMap(s -> s, s -> Arrays.asList(s))).get(\"b\").get(0).length();");
	}

	/**
	 * The arguments determine the type variables together, even if a lambda comes before the argument it depends on
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testOrderOfArguments(EvaluationMode mode) throws ParseException {
		assertResult(mode, "3",	"return apply(x -> x.length(), () -> \"abc\").intValue();");
		assertResult(mode, "3",	"return apply(x -> { return x.length(); }, () -> { return \"abc\"; }).intValue();");
		assertResult(mode, "3",	"return apply((String x) -> x.length(), () -> \"abc\").intValue();");
		assertResult(mode, "6",	"Map<String, List<Integer>> m = new TreeMap<>(); m.computeIfAbsent(\"a\", k -> new ArrayList<>()).add(6); return m.get(\"a\").get(0).intValue();");
		assertResult(mode, "1",	"return getChannels().stream().map(c -> switch (c.getName()) { case \"a\" -> Arrays.asList(1); default -> Arrays.asList(2); }).findFirst().get().get(0).intValue();");
	}

	/**
	 * All results of a conditional, a switch or a lambda determine the type variables of the enclosing call
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testSeveralResults(EvaluationMode mode) throws ParseException {
		assertResult(mode, "1",	"return channels.stream().map(c -> switch (c.getName()) { case \"a\" -> c.getName(); default -> \"x\"; }).findFirst().get().length();");
		assertResult(mode, "1",	"return channels.stream().map(c -> c.getMean() > 1 ? null : c.getName()).findFirst().get().length();");
		assertResult(mode, "1",	"return channels.stream().map(c -> c.getMean() > 1 ? Arrays.asList(c.getName()) : Arrays.asList(\"x\")).findFirst().get().get(0).length();");
		assertResult(mode, "2",	"return Optional.of(channels.isEmpty() ? Arrays.asList(1) : Arrays.asList(2)).get().get(0).intValue();");
	}

	/**
	 * A variadic parameter expects an array or an element, so an argument has two expected types
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testSeveralResultsForVariadicParameter(EvaluationMode mode) throws ParseException {
		assertResult(mode, "2",	"return Arrays.asList(channels.isEmpty() ? Arrays.asList(1) : Arrays.asList(2)).get(0).get(0).intValue();");
		assertResult(mode, "2",	"return Stream.of(channels.isEmpty() ? Arrays.asList(1) : Arrays.asList(2)).findFirst().get().get(0).intValue();");
		assertResult(mode, "2",	"return Arrays.asList(switch (channels.size()) { case 1 -> Arrays.asList(1); default -> Arrays.asList(2); }).get(0).get(0).intValue();");
		// the results of a switch expression are not converted to a common numeric type, those of a conditional are
		assertResult(mode, "1",		"return Arrays.asList(switch (channels.size()) { case 1 -> 2.5; default -> 1; }).get(0);");
		assertResult(mode, "1.0",	"return Arrays.asList(channels.isEmpty() ? 2.5 : 1).get(0);");
		assertResult(mode, "1",		"return channels.stream().map(c -> switch (c.getName()) { case \"a\" -> 1; default -> 2.5; }).findFirst().get();");
	}

	/**
	 * Overloads with another number of parameters do not matter for the expected type of an argument
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testOverloadsWithOtherNumberOfParameters(EvaluationMode mode) throws ParseException {
		assertResult(mode, "bb",	"return max(Comparator.comparing(c -> c.getMean()));");
	}

	/**
	 * The type of the first argument is not expected as result of the lambda. All results have the type {@code Number}.
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testDifferentTypes(EvaluationMode mode) throws ParseException {
		assertResult(mode, "3.5",	"var x = getOrElse(1, () -> 2.5); x = 3.5; return x;");
		assertResult(mode, "3.5",	"var x = getOrElse(1, () -> number(Arrays.asList(2.5))); x = 3.5; return x;");
		assertResult(mode, "Double",	"var x = getOrElse(new ArrayList<>(Arrays.asList(1)), () -> new ArrayList<>(Arrays.asList(2.5))).get(0); return x.getClass().getSimpleName();");
	}

	/**
	 * The inferred types are not only used, but also checked
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testErrors(EvaluationMode mode) {
		assertError(mode, "return getChannels().stream().map(c -> c.getName()).map(n -> n.getMean()).count();",	"Unknown method 'getMean'");
		assertError(mode, "return Arrays.asList(\"a\").get(0).getMean();",	"Unknown method 'getMean'");
		assertError(mode, "return new ArrayList<>(getChannels()).get(0).length();",	"Unknown method 'length'");
	}

	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testCompletion(EvaluationMode mode) throws ParseException {
		assertFirstCompletion(mode, "getMean()",	"new ArrayList<>(getChannels()).get(0).getMe");
		assertFirstCompletion(mode, "getMean()",	"getChannels().stream().map(c -> c).forEach(c -> c.getMe");
		assertFirstCompletion(mode, "getMean()",	"getChannels().stream().sorted(Comparator.comparing(c -> c.getMe");
	}

	/**
	 * Inferred types are cached, also those of calls in a loop and in the body of a lambda
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testRepeatedExecution(EvaluationMode mode) throws ParseException {
		String code = "int s = 0; for (int i = 0; i < 3; i++) { s += getChannels().stream().map(c -> Arrays.asList(c.getName(), \"x\")).map(l -> l.get(0).length()).reduce(0, (a, b) -> a + b); } return s;";
		CompiledExpression expression = createParserBuilder(mode).createCodeParser().compileForType(code, TestClass.class);
		for (int i = 0; i < 3; i++) {
			assertEquals(9, expression.evaluate(new TestClass()));
		}
	}

	/**
	 * The handler of an extension can return a more specific type in the execution than in the analysis. Then another
	 * overload can match than before.
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testChangedArgumentType(EvaluationMode mode) throws ParseException {
		CompiledExpression expression = createParserBuilder(mode).createExpressionParser().compileForType("overloaded(#next())", TestClass.class);
		TestClass testObject = new TestClass();
		assertEquals("T",		expression.evaluate(testObject));
		assertEquals("List",	expression.evaluate(testObject));
		assertEquals("T",		expression.evaluate(testObject));
	}

	private static void assertResult(EvaluationMode mode, String expectedResult, String code) throws ParseException {
		assertEquals(expectedResult, String.valueOf(createParserBuilder(mode).createCodeParser().evaluate(code, new TestClass())), code);
	}

	private static void assertError(EvaluationMode mode, String code, String expectedMessage) {
		SemanticException e = assertThrows(SemanticException.class, () -> createParserBuilder(mode).createCodeParser().evaluate(code, new TestClass()), code);
		assertTrue(e.getMessage().contains(expectedMessage), e.getMessage());
	}

	private static void assertFirstCompletion(EvaluationMode mode, String expectedCompletion, String code) throws ParseException {
		Optional<CodeCompletion> completion = createParserBuilder(mode).createCodeParser().getCompletions(code, code.length(), new TestClass()).stream()
			.min(Parsers.COMPLETION_COMPARATOR);
		assertEquals(expectedCompletion, completion.map(CodeCompletion::toString).orElse(null), code);
	}

	private static ExpressionParserBuilder createParserBuilder(EvaluationMode mode) {
		return Parsers.createExpressionParserBuilder(ParserSettingsBuilder.create()
			.evaluationMode(mode)
			.importPackages(Arrays.asList("java.util", "java.util.function", "java.util.stream"))
			.importClasses(Arrays.asList(Channel.class, Circle.class, Square.class))
			.extension(new RuntimeTypeExtension())
			.build());
	}

	/**
	 * {@code #x}: {@code x} with its runtime class as declared type
	 */
	private static final class RuntimeTypeNode extends AbstractNode
	{
		private final Node	operand;

		RuntimeTypeNode(int start, int end, Node operand) {
			super(start, end);
			this.operand = operand;
		}

		@Override
		public List<Node> getChildren() {
			return Collections.singletonList(operand);
		}
	}

	private static final class RuntimeTypeExtension implements ZenodotExtension
	{
		@Override
		public void configure(GrammarBuilder grammar, ResolverBuilder resolver) {
			grammar.prefix("#", RuntimeTypeExtension::parse);
			resolver.handler(RuntimeTypeNode.class, (node, ctx) -> {
				Value value = ctx.evaluateObject(node.operand);
				return value.isIndeterminate() ? value : Value.of(value.getObject(), JavaTypes.of(value.getObject().getClass()));
			});
		}

		private static Node parse(Parser parser, Token token) {
			Node operand = parser.parseExpression(JavaGrammar.MEMBER_ACCESS - 1);
			return new RuntimeTypeNode(token.getStart(), Math.max(operand.getEnd(), token.getEnd()), operand);
		}
	}

	public interface Shape
	{
		double area();
	}

	public static class Circle implements Shape
	{
		@Override
		public double area() {
			return 1;
		}
	}

	public static class Square implements Shape
	{
		@Override
		public double area() {
			return 2;
		}
	}

	public static class Channel
	{
		private final String	name;
		private final double	mean;
		private Group			group;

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

		public List<Double> getValues() {
			return Arrays.asList(mean, mean + 1);
		}

		public Group getGroup() {
			return group;
		}
	}

	public static class Group
	{
		private final String		title;
		private final List<Channel>	channels;

		Group(String title, List<Channel> channels) {
			this.title = title;
			this.channels = channels;
			channels.forEach(channel -> channel.group = this);
		}

		public String getTitle() {
			return title;
		}

		public List<Channel> getChannels() {
			return channels;
		}
	}

	public static class TestClass
	{
		public final List<Channel>			channels	= Arrays.asList(new Channel("a", 1), new Channel("bb", 3));
		public final List<Group>			groups		= Collections.singletonList(new Group("a", channels));
		public final Map<String, Channel>	map			= new TreeMap<>();
		private int							numCalls;

		public TestClass() {
			channels.forEach(channel -> map.put(channel.getName(), channel));
		}

		public List<Channel> getChannels() {
			return channels;
		}

		/**
		 * Returns a text and a list alternately
		 */
		public Object next() {
			return numCalls++ % 2 == 0 ? "text" : new ArrayList<>();
		}

		public <T> String overloaded(T value) {
			return "T";
		}

		public <T> String overloaded(List<T> value) {
			return "List";
		}

		public <A, B> B apply(Function<A, B> function, Supplier<A> supplier) {
			return function.apply(supplier.get());
		}

		public <T> T first(T value, List<T> values) {
			return value;
		}

		public String max(Comparator<Channel> comparator) {
			return Collections.max(channels, comparator).getName();
		}

		public String max(Comparator<String> comparator, int numCharacters) {
			throw new UnsupportedOperationException();
		}

		public <T> T getOrElse(T value, Supplier<T> supplier) {
			return supplier.get();
		}

		public <T extends Number> T number(List<T> values) {
			return values.get(0);
		}
	}
}
