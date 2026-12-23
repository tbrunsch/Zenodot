package dd.kms.zenodot.v2.java.types;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.util.*;
import java.util.stream.Stream;

/**
 * Inferred types of calls. The expected types have been recorded from {@code javac} for the call in front of each check. A
 * comment tells where Zenodot differs on purpose.
 */
class TypeInferenceTest
{
	interface Shape {}
	static class Circle implements Shape {}
	static class Square implements Shape {}
	static class Channel {}

	/**
	 * The types of the arguments
	 */
	static class Types
	{
		public String						string;
		public int							i;
		public Integer						integer;
		public double						d;
		public Circle						circle;
		public Square						square;
		public List<Channel>				list;
		@SuppressWarnings("rawtypes")
		public List							raw;
		public List<? extends Channel>		extending;
		public List<Integer>				integers;
		public List<String>					strings;
		public List<Object>					objects;
		public Channel[]					array;
		public Stream<Channel>				stream;
		public Optional<List<Object>>		optional;
		public Map<String, List<Channel>>	map;
	}

	static <T> T same(List<T> a, List<T> b) {
		return null;
	}

	static <T extends Collection<E>, E> T fill(T collection, E element) {
		return null;
	}

	private static JavaType type(String fieldName) {
		try {
			return JavaTypes.of(Types.class.getField(fieldName).getGenericType());
		} catch (NoSuchFieldException e) {
			throw new IllegalArgumentException(e);
		}
	}

	private static Executable find(Class<?> clazz, String name, int numParameters) {
		Executable[] executables = name.equals("new") ? clazz.getDeclaredConstructors() : clazz.getDeclaredMethods();
		return Arrays.stream(executables)
			.filter(executable -> executable instanceof Constructor || executable.getName().equals(name))
			.filter(executable -> executable.getParameterCount() == numParameters && !executable.isSynthetic())
			.filter(executable -> numParameters == 0 || !executable.getParameterTypes()[0].isPrimitive() && !executable.getParameterTypes()[0].getName().endsWith("IntFunction"))
			.findFirst()
			.orElseThrow(IllegalArgumentException::new);
	}

	/**
	 * Returns the type of a call with conditions for the arguments. It is still open.
	 */
	private static JavaType call(JavaType target, Executable executable, JavaType... argumentTypes) {
		CallTypes types = TypeInference.openCall(executable, executable.getGenericParameterTypes(), target);
		for (int i = 0; i < argumentTypes.length; i++) {
			List<JavaType> parameterTypes = types.getParameterTypes();
			JavaType parameterType = parameterTypes.get(Math.min(i, parameterTypes.size() - 1));
			boolean isVariadic = executable.isVarArgs() && argumentTypes[i].getComponentType() == null;
			TypeInference.addAssignment(argumentTypes[i], isVariadic ? parameterType.getComponentType() : parameterType);
		}
		return types.getReturnType();
	}

	private static JavaType call(Class<?> clazz, String name, int numParameters, JavaType... argumentTypes) {
		return call(null, find(clazz, name, numParameters), argumentTypes);
	}

	private static JavaType asList(JavaType... argumentTypes) {
		return call(Arrays.class, "asList", 1, argumentTypes);
	}

	private static JavaType newArrayList(JavaType argumentType) {
		return call(TypeInference.openTypeArguments(ArrayList.class), find(ArrayList.class, "new", 1), argumentType);
	}

	/**
	 * Returns the type of a call of {@code Stream.map} with a lambda that returns {@code resultType}
	 */
	private static JavaType map(JavaType resultType) {
		Method map = (Method) find(Stream.class, "map", 1);
		CallTypes types = TypeInference.openCall(map, map.getGenericParameterTypes(), type("stream"));
		JavaType function = types.getParameterTypes().get(0);
		Method apply = Arrays.stream(function.toClass().getMethods()).filter(method -> method.getName().equals("apply")).findFirst().get();
		assertType("Channel", GenericTypes.getFunctionParameterTypes(function, apply).get(0));
		TypeInference.addAssignment(resultType, GenericTypes.getFunctionReturnType(function, apply));
		return types.getReturnType();
	}

	/**
	 * Returns the type of a call whose result is assigned to {@code expectedType}
	 */
	private static JavaType assign(JavaType expectedType, JavaType callType) {
		TypeInference.addAssignment(callType, expectedType);
		return callType;
	}

	private static void assertType(String expectedName, JavaType type) {
		String name = TypeInference.close(type).getName()
			.replace(TypeInferenceTest.class.getName() + ".", "")
			.replace("java.util.stream.", "").replace("java.util.", "").replace("java.lang.", "");
		Assertions.assertEquals(expectedName, name);
	}

	@Test
	void testArguments() {
		// Arrays.asList(string, string)
		assertType("List<String>", asList(type("string"), type("string")));
		// Arrays.asList(i)
		assertType("List<Integer>", asList(type("i")));
		// Arrays.asList(null, string)
		assertType("List<String>", asList(JavaTypes.NULL_TYPE, type("string")));
		// Arrays.asList(array)
		assertType("List<Channel>", asList(type("array")));
		// Collections.max(integers)
		assertType("Integer", call(Collections.class, "max", 1, type("integers")));
		// same(integers, integers)
		assertType("Integer", call(TypeInferenceTest.class, "same", 2, type("integers"), type("integers")));
		// Collections.unmodifiableList(list)
		assertType("List<Channel>", call(Collections.class, "unmodifiableList", 1, type("list")));
		// list.toArray(array)
		assertType("Channel[]", call(type("list"), find(List.class, "toArray", 1), type("array")));
		// raw.toArray(array): methods of raw types are not generic
		assertType("Object[]", call(type("raw"), find(List.class, "toArray", 1), type("array")));
	}

	@Test
	void testDiamond() {
		// new ArrayList<>(list)
		assertType("ArrayList<Channel>", newArrayList(type("list")));
		// List<String> x = new ArrayList<>(…), without conditions from the argument
		assertType("ArrayList<String>", assign(type("strings"), TypeInference.openTypeArguments(ArrayList.class)));
	}

	/**
	 * Java captures the wildcard: {@code List<capture of ? extends Channel>}. The elements are channels in both cases.
	 */
	@Test
	void testWildcards() {
		// Collections.unmodifiableList(extending)
		assertType("List<Channel>", call(Collections.class, "unmodifiableList", 1, type("extending")));
		// new ArrayList<>(extending)
		assertType("ArrayList<Channel>", newArrayList(type("extending")));
	}

	@Test
	void testCommonSuperTypes() {
		// Arrays.asList(circle, square)
		assertType("List<Shape>", asList(type("circle"), type("square")));
		// Arrays.asList(integer, d): in Java also the interfaces that the classes have in common
		assertType("List<Number>", asList(type("integer"), type("d")));
		// Arrays.asList(string, integer): in Java only the interfaces that the classes have in common
		assertType("List<?>", asList(type("string"), type("integer")));
		// Arrays.asList(list, extending): in Java List<List<? extends Channel>>
		assertType("List<List<?>>", asList(type("list"), type("extending")));
	}

	@Test
	void testExpectedTypes() {
		// List<String> x = Collections.emptyList()
		assertType("List<String>", assign(type("strings"), call(Collections.class, "emptyList", 0)));
		// List<Object> x = Arrays.asList(string)
		assertType("List<Object>", assign(type("objects"), asList(type("string"))));
		// Collections.emptyList(): List<Object> in Java
		assertType("List<?>", call(Collections.class, "emptyList", 0));
	}

	/**
	 * The type variables of a nested call are determined together with those of the outer call
	 */
	@Test
	void testNestedCalls() {
		// Optional.of(Arrays.asList(string))
		assertType("Optional<List<String>>", call(Optional.class, "of", 1, asList(type("string"))));
		// Optional<List<Object>> x = Optional.of(Arrays.asList(string))
		assertType("Optional<List<Object>>", assign(type("optional"), call(Optional.class, "of", 1, asList(type("string")))));
		// Collections.singletonMap(string, Arrays.asList(i))
		assertType("Map<String, List<Integer>>", call(Collections.class, "singletonMap", 2, type("string"), asList(type("i"))));
		// Map<String, List<Channel>> x = Collections.singletonMap("a", Collections.emptyList())
		assertType("Map<String, List<Channel>>", assign(type("map"), call(Collections.class, "singletonMap", 2, type("string"), call(Collections.class, "emptyList", 0))));
	}

	@Test
	void testLambdaResults() {
		// stream.map(c -> string)
		assertType("Stream<String>", map(type("string")));
		// stream.map(c -> i)
		assertType("Stream<Integer>", map(type("i")));
		// stream.map(c -> Arrays.asList(circle))
		assertType("Stream<List<Circle>>", map(asList(type("circle"))));
	}

	@Test
	void testJoin() {
		// Optional.of(b ? Arrays.asList(string) : Arrays.asList(string))
		assertType("Optional<List<String>>", call(Optional.class, "of", 1, TypeInference.join(Arrays.asList(asList(type("string")), asList(type("string"))))));
		// Optional.of(b ? Arrays.asList(string) : Collections.emptyList()): Optional<List<? extends Object>> in Java
		assertType("Optional<List<?>>", call(Optional.class, "of", 1, TypeInference.join(Arrays.asList(asList(type("string")), call(Collections.class, "emptyList", 0)))));
		// stream.map(c -> b ? null : circle)
		assertType("Stream<Circle>", map(TypeInference.join(Arrays.asList(JavaTypes.NULL_TYPE, type("circle")))));
		assertType("Object", TypeInference.join(Collections.emptyList()));
	}

	/**
	 * Contradictions are no errors. {@code javac} rejects these calls.
	 */
	@Test
	void testContradictions() {
		// same(integers, strings)
		assertType("Object", call(TypeInferenceTest.class, "same", 2, type("integers"), type("strings")));
		// List<String> x = Arrays.asList(i)
		assertType("List<String>", assign(type("strings"), asList(type("i"))));
	}

	/**
	 * A type parameter can have a bound that contains other type parameters
	 */
	@Test
	void testDeclaredBounds() {
		JavaType openType = call(TypeInferenceTest.class, "fill", 2);
		Assertions.assertTrue(TypeInference.isOpen(openType));
		assertType("Collection<?>", TypeInference.getType(openType));
		// fill(strings, …)
		assertType("List<String>", call(TypeInferenceTest.class, "fill", 2, type("strings")));
	}

	/**
	 * The type of a lambda parameter must not change after the body of the lambda has been analysed
	 */
	@Test
	void testCloseIfKnown() {
		JavaType listType = asList();
		JavaType elementType = listType.getTypeArguments().get(0);
		Assertions.assertFalse(TypeInference.isKnown(elementType));
		assertType("Object", TypeInference.closeIfKnown(elementType));
		Assertions.assertTrue(TypeInference.isOpen(listType));

		TypeInference.addAssignment(type("circle"), elementType);
		assertType("Circle", TypeInference.closeIfKnown(elementType));
		Assertions.assertFalse(TypeInference.isOpen(listType));
		TypeInference.addAssignment(type("square"), elementType);
		assertType("List<Circle>", listType);
	}
}
