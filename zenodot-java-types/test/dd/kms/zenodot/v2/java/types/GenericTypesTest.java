package dd.kms.zenodot.v2.java.types;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Types of members for given type arguments. The expected types are those of Java.
 */
class GenericTypesTest
{
	static class Channel {}

	static class Box<T extends Number>
	{
		public T get() { return null; }
		public List<T> all() { return null; }
		public List<String> names() { return null; }
		public T[] array() { return null; }
		public <S extends T> S sub() { return null; }
	}

	static class Pair<A, B> extends ArrayList<A>
	{
		public B second() { return null; }
	}

	static class Sets<A> extends ArrayList<Set<A>> {}

	static class Strings extends ArrayList<String> {}

	static class Names<T extends List<String>>
	{
		public T get() { return null; }
	}

	static class Outer<T>
	{
		class Inner
		{
			public T get() { return null; }
		}

		public Inner inner() { return null; }
	}

	/**
	 * The declared types whose members are tested
	 */
	static class Types
	{
		public List<Channel>							list;
		public List<? extends Channel>					extending;
		public List<? super Channel>					superList;
		public List<?>									unknown;
		@SuppressWarnings("rawtypes")
		public List										raw;
		public Map<String, Channel>						map;
		public Map<String, ? extends List<Channel>>		nested;
		public Stream<Channel>							stream;
		public Box<?>									box;
		public Box<? super Integer>						superBox;
		@SuppressWarnings("rawtypes")
		public Box										rawBox;
		public Names<?>									names;
		public Enum<?>									enumConstant;
		public Outer<String>							outer;
		public Strings									strings;
		public List<Channel>[]							array;
	}

	private static JavaType type(String fieldName) {
		try {
			return JavaTypes.of(Types.class.getField(fieldName).getGenericType());
		} catch (NoSuchFieldException e) {
			throw new IllegalArgumentException(e);
		}
	}

	private static Method getMethod(JavaType type, String name, int numParameters) {
		return Arrays.stream(type.toClass().getMethods())
			.filter(method -> method.getName().equals(name) && method.getParameterCount() == numParameters && !method.isBridge())
			.findFirst()
			.orElseThrow(IllegalArgumentException::new);
	}

	private static JavaType call(JavaType target, String name, int numParameters) {
		Method method = getMethod(target, name, numParameters);
		return GenericTypes.getMemberType(target, method.getDeclaringClass(), method.getGenericReturnType());
	}

	/**
	 * Returns the types of the parameters of a lambda that is passed to a method
	 */
	private static List<JavaType> getLambdaParameters(JavaType target, String name, int numParameters, int argIndex) {
		Method method = getMethod(target, name, numParameters);
		JavaType functionalInterface = GenericTypes.getMemberType(target, method.getDeclaringClass(), method.getGenericParameterTypes()[argIndex]);
		return GenericTypes.getFunctionParameterTypes(functionalInterface, getFunctionalMethod(functionalInterface));
	}

	private static Method getFunctionalMethod(JavaType functionalInterface) {
		return Arrays.stream(functionalInterface.toClass().getMethods())
			.filter(method -> Modifier.isAbstract(method.getModifiers()) && !method.getName().equals("equals"))
			.findFirst()
			.orElseThrow(IllegalArgumentException::new);
	}

	private static void assertType(String expectedName, JavaType type) {
		String name = type.getName()
			.replace(GenericTypesTest.class.getName() + ".", "")
			.replace("java.util.stream.", "").replace("java.util.function.", "").replace("java.util.", "").replace("java.lang.", "");
		Assertions.assertEquals(expectedName, name);
	}

	private static void assertTypes(String expectedNames, List<JavaType> types) {
		String[] names = expectedNames.split("; ");
		Assertions.assertEquals(names.length, types.size());
		for (int i = 0; i < names.length; i++) {
			assertType(names[i], types.get(i));
		}
	}

	@Test
	void testReturnTypes() {
		assertType("Channel", call(type("list"), "get", 1));
		assertType("Stream<Channel>", call(type("list"), "stream", 0));
		assertType("Stream<Channel>", call(type("stream"), "filter", 1));
		assertType("Channel", call(type("map"), "get", 1));
		assertType("Set<Map.Entry<String, Channel>>", call(type("map"), "entrySet", 0));
		assertType("Channel", call(call(type("nested"), "get", 1), "get", 1));
		assertType("String", call(type("strings"), "get", 1));
		assertType("int", call(type("list"), "size", 0));
	}

	@Test
	void testWildcards() {
		assertType("Channel", call(type("extending"), "get", 1));
		assertType("Object", call(type("superList"), "get", 1));
		assertType("Object", call(type("unknown"), "get", 1));
		assertType("Iterator<? extends Channel>", call(type("extending"), "iterator", 0));
	}

	@Test
	void testDeclaredBounds() {
		assertType("Number", call(type("box"), "get", 0));
		assertType("Number", call(type("superBox"), "get", 0));
		assertType("Number", call(call(type("box"), "all", 0), "get", 1));
		assertType("Number[]", call(type("box"), "array", 0));
		assertType("String", call(call(type("names"), "get", 0), "get", 1));
		assertType("Class<? extends Enum<?>>", call(type("enumConstant"), "getDeclaringClass", 0));
	}

	/**
	 * The members of a raw type are erased, those of a type with unknown type arguments are not
	 */
	@Test
	void testRawTypes() {
		assertType("Object", call(type("raw"), "get", 1));
		assertType("Iterator", call(type("raw"), "iterator", 0));
		assertType("Number", call(type("rawBox"), "get", 0));
		assertType("List", call(type("rawBox"), "names", 0));
		assertType("List<String>", call(JavaTypes.withUnknownArguments(Box.class), "names", 0));
	}

	/**
	 * Type variables of methods are unknown here, see {@link TypeInference}
	 */
	@Test
	void testTypeVariablesOfMethods() {
		assertType("Stream<?>", call(type("stream"), "map", 1));
		assertType("Object", call(type("stream"), "reduce", 3));
		assertType("Number", call(type("box"), "sub", 0));
		assertType("Integer", call(JavaTypes.parameterized(Box.class, Integer.class), "sub", 0));
	}

	@Test
	void testLambdaParameters() {
		assertTypes("Channel; Channel", getLambdaParameters(type("list"), "sort", 1, 0));
		assertTypes("Channel; Channel", getLambdaParameters(type("extending"), "sort", 1, 0));
		assertTypes("Object; Object", getLambdaParameters(type("superList"), "sort", 1, 0));
		assertTypes("Object; Object", getLambdaParameters(type("raw"), "sort", 1, 0));
		assertTypes("Number", getLambdaParameters(call(type("box"), "all", 0), "forEach", 1, 0));
		assertTypes("Channel", getLambdaParameters(type("stream"), "map", 1, 0));
		assertTypes("Channel", getLambdaParameters(call(type("extending"), "stream", 0), "filter", 1, 0));
		assertTypes("String; Channel", getLambdaParameters(type("map"), "forEach", 1, 0));
	}

	@Test
	void testLambdaReturnType() {
		JavaType function = JavaTypes.parameterized(Function.class, Arrays.asList(
			JavaTypes.wildcardSuper(JavaTypes.of(String.class)), JavaTypes.wildcardExtends(JavaTypes.of(Channel.class))));
		assertType("Channel", GenericTypes.getFunctionReturnType(function, getFunctionalMethod(function)));
	}

	@Test
	void testElementType() {
		assertType("Channel", GenericTypes.getElementType(type("list")));
		assertType("Map.Entry<String, Channel>", GenericTypes.getElementType(call(type("map"), "entrySet", 0)));
		assertType("String", GenericTypes.getElementType(type("strings")));
		assertType("Object", GenericTypes.getElementType(type("raw")));
		assertType("Object", GenericTypes.getElementType(JavaTypes.OBJECT));
	}

	@Test
	void testRuntimeTypes() {
		assertType("ArrayList<Channel>", GenericTypes.getRuntimeType(type("list"), ArrayList.class));
		assertType("ArrayList<? extends Channel>", GenericTypes.getRuntimeType(type("extending"), ArrayList.class));
		assertType("Pair<Channel, ?>", GenericTypes.getRuntimeType(type("list"), Pair.class));
		assertType("Strings", GenericTypes.getRuntimeType(type("list"), Strings.class));
		assertType("ArrayList<?>", GenericTypes.getRuntimeType(JavaTypes.OBJECT, ArrayList.class));
		assertType("ArrayList<?>", GenericTypes.getRuntimeType(type("raw"), ArrayList.class));
		assertType("ArrayList<?>", GenericTypes.getRuntimeType(type("map"), ArrayList.class));
		JavaType listOfSets = JavaTypes.parameterized(List.class, Collections.singletonList(JavaTypes.parameterized(Set.class, String.class)));
		assertType("Sets<String>", GenericTypes.getRuntimeType(listOfSets, Sets.class));
		assertType("ArrayList<Channel>[]", GenericTypes.getRuntimeType(type("array"), ArrayList[].class));
		assertType("Channel", call(GenericTypes.getRuntimeType(type("list"), Arrays.asList(1).getClass()), "get", 1));
	}

	/**
	 * Classes that are not generic, but use the type variables of an enclosing class or method
	 */
	@Test
	void testRuntimeTypesUseTypeVariablesOfEnclosingClassesAndMethods() {
		JavaType entrySet = call(type("map"), "entrySet", 0);
		JavaType runtimeEntrySet = GenericTypes.getRuntimeType(entrySet, new TreeMap<>().entrySet().getClass());
		assertType("Map.Entry<String, Channel>", GenericTypes.getElementType(runtimeEntrySet));
		assertType("Channel", call(GenericTypes.getElementType(runtimeEntrySet), "getValue", 0));
		assertType("Channel", GenericTypes.getElementType(GenericTypes.getRuntimeType(type("list"), createAnonymousList().getClass())));
	}

	private static <T> List<T> createAnonymousList() {
		return new ArrayList<T>() {};
	}

	@Test
	void testInnerClassUsesTypeArgumentsOfOuterClass() {
		assertType("String", call(call(type("outer"), "inner", 0), "get", 0));
	}

	@Test
	void testArrays() {
		assertType("List<Channel>[]", type("array"));
		assertType("Channel", call(type("array").getComponentType(), "get", 1));
		Assertions.assertEquals(JavaTypes.of(String[].class), JavaTypes.arrayOf(JavaTypes.of(String.class)));
		Assertions.assertEquals(List[].class, type("array").toClass());
	}

	@Test
	void testParameterizedChecksTypeArguments() {
		Assertions.assertEquals(type("list"), JavaTypes.parameterized(List.class, Channel.class));
		Assertions.assertThrows(IllegalArgumentException.class, () -> JavaTypes.parameterized(Map.class, String.class));
		Assertions.assertThrows(IllegalArgumentException.class, () -> JavaTypes.parameterized(List.class, int.class));
	}

	/**
	 * A type need not have a class of its own, e.g. a class declared in a script
	 */
	@Test
	void testOwnImplementationOfJavaType() {
		JavaType scriptClass = new JavaType() {
			@Override
			public Class<?> toClass() {
				return null;
			}

			@Override
			public String getName() {
				return "ScriptClass";
			}
		};
		JavaType list = JavaTypes.parameterized(List.class, Collections.singletonList(scriptClass));
		Assertions.assertSame(scriptClass, call(list, "get", 1));
		assertType("Stream<ScriptClass>", call(list, "stream", 0));
		assertTypes("ScriptClass; ScriptClass", getLambdaParameters(list, "sort", 1, 0));
		assertType("ArrayList<ScriptClass>", GenericTypes.getRuntimeType(list, ArrayList.class));
		assertType("ScriptClass[]", JavaTypes.arrayOf(scriptClass));
	}
}
