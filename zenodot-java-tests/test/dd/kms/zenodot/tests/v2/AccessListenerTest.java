package dd.kms.zenodot.tests.v2;

import com.google.common.collect.ImmutableSet;
import dd.kms.zenodot.v2.core.access.AccessListener;
import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parser.Diagnostic;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.ZenodotExtension;
import dd.kms.zenodot.v2.java.api.eval.NodeHandler;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.common.AccessModifier;
import dd.kms.zenodot.v2.java.syntax.nodes.MethodCallNode;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Access listeners get every access, tagged or not, and the report lists every use of a construct
 */
public class AccessListenerTest
{
	private static final String	CODE	= "int n = count(); String s = String.valueOf(n); return s;";

	@Test
	public void testListenerGetsUntaggedAccesses() throws Exception {
		List<Object> accessedConstructs = new ArrayList<>();
		ExpressionParser parser = createParser(access -> accessedConstructs.add(access.getConstruct()));
		assertEquals("3", parser.execute(CODE, new TestClass()));
		Method count = TestClass.class.getDeclaredMethod("count");
		Method valueOf = String.class.getMethod("valueOf", int.class);
		assertEquals(Arrays.asList(count, valueOf), accessedConstructs);
	}

	@Test
	public void testReportContainsUntaggedUses() throws Exception {
		ExpressionParser parser = createParser(access -> {});
		List<ConstructUse> uses = parser.getConstructs(CODE, true, new TestClass());
		Set<Object> constructs = uses.stream().map(ConstructUse::getConstruct).collect(Collectors.toSet());
		Method count = TestClass.class.getDeclaredMethod("count");
		Method valueOf = String.class.getMethod("valueOf", int.class);
		// classes appear in the report, but not at runtime (see testListenerGetsUntaggedAccesses); primitive types not at all
		assertEquals(ImmutableSet.of(count, String.class, valueOf), constructs);
		assertTrue(uses.stream().allMatch(use -> use.getTags().isEmpty()));
	}

	@Test
	public void testAllowList() throws Exception {
		Set<Object> allowedConstructs = ImmutableSet.of(TestClass.class.getDeclaredMethod("count"));
		ExpressionParser parser = createParser(access -> {
			if (!allowedConstructs.contains(access.getConstruct())) {
				throw new SecurityException(access.getConstruct() + " is not allowed");
			}
		});
		TestClass testInstance = new TestClass();
		assertEquals(3, parser.execute("return count();", testInstance));
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.execute("int n = count(); deleteAll(); return n;", testInstance));
		assertInstanceOf(SecurityException.class, e.getCause());
		assertEquals(3, testInstance.count());
	}

	/**
	 * Access listeners are called during the execution, so a denied access is the only error in the list
	 */
	@Test
	public void testDeniedAccessIsListed() {
		ExpressionParser parser = createParser(access -> {
			if (access.getConstruct() instanceof Method && ((Method) access.getConstruct()).getName().equals("deleteAll")) {
				throw new SecurityException("deleteAll is not allowed");
			}
		});
		String code = "int n = count(); deleteAll();";
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.execute(code, new TestClass()));
		List<Diagnostic> errors = e.getErrors();
		assertEquals(1, errors.size(), errors::toString);
		Diagnostic error = errors.get(0);
		assertEquals(Diagnostic.Kind.EVALUATION, error.getKind());
		assertEquals(code.indexOf("deleteAll"), error.getStart());
		assertInstanceOf(SecurityException.class, error.getCause());
		assertSame(e.getCause(), error.getCause());
	}

	/**
	 * An extension that replaces the handler of a Java node does not turn the node into a construct
	 */
	@Test
	public void testReplacedJavaHandlerIsNotReported() throws Exception {
		ZenodotExtension replaceMethodCallHandler = (grammar, resolver) -> {
			NodeHandler<? super MethodCallNode> javaHandler = resolver.getHandler(MethodCallNode.class);
			resolver.handler(MethodCallNode.class, javaHandler::evaluate);
		};
		List<Object> accessedConstructs = new ArrayList<>();
		ExpressionParser parser = Parsers.createExpressionParser(createSettings(access -> accessedConstructs.add(access.getConstruct()))
			.extension(replaceMethodCallHandler)
			.build());
		parser.execute(CODE, new TestClass());
		List<ConstructUse> uses = parser.getConstructs(CODE, true, new TestClass());
		assertFalse(uses.stream().anyMatch(use -> isNodeClass(use.getConstruct())), uses::toString);
		assertFalse(accessedConstructs.stream().anyMatch(AccessListenerTest::isNodeClass), accessedConstructs::toString);
	}

	private static boolean isNodeClass(Object construct) {
		return construct instanceof Class && Node.class.isAssignableFrom((Class<?>) construct);
	}

	private static ExpressionParser createParser(AccessListener listener) {
		return Parsers.createExpressionParser(createSettings(listener).build());
	}

	private static ParserSettingsBuilder createSettings(AccessListener listener) {
		return ParserSettingsBuilder.create()
			.minimumMethodAccessModifier(AccessModifier.PACKAGE_PRIVATE)
			.extension((grammar, resolver) -> resolver.accessListener(listener));
	}

	static class TestClass
	{
		private final List<String>	elements	= new ArrayList<>(Arrays.asList("a", "b", "c"));

		int count() {
			return elements.size();
		}

		void deleteAll() {
			elements.clear();
		}
	}
}
