package dd.kms.zenodot.tests.v2;

import com.google.common.collect.ImmutableSet;
import dd.kms.zenodot.v2.core.access.AccessListener;
import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parser.Diagnostic;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExecutionAbortedException;
import dd.kms.zenodot.v2.java.api.ParserBuilder;
import dd.kms.zenodot.v2.java.api.JavaParser;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.ZenodotExtension;
import dd.kms.zenodot.v2.java.api.eval.NodeHandler;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.common.AccessModifier;
import dd.kms.zenodot.v2.java.syntax.nodes.MethodCallNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.lang.reflect.Method;
import java.time.Duration;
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
		CodeParser parser = createParser(access -> accessedConstructs.add(access.getConstruct()));
		assertEquals("3", parser.evaluate(CODE, new TestClass()));
		Method count = TestClass.class.getDeclaredMethod("count");
		Method valueOf = String.class.getMethod("valueOf", int.class);
		assertEquals(Arrays.asList(count, valueOf), accessedConstructs);
	}

	@Test
	public void testReportContainsUntaggedUses() throws Exception {
		CodeParser parser = Parsers.createCodeParser(createSettings(access -> {}).reportUnknownPackages(false).build());
		List<ConstructUse> uses = parser.getConstructs(CODE, new TestClass()).getUses();
		Set<Object> constructs = uses.stream().map(ConstructUse::getConstruct).collect(Collectors.toSet());
		Method count = TestClass.class.getDeclaredMethod("count");
		Method valueOf = String.class.getMethod("valueOf", int.class);
		// classes appear in the report, but not at runtime (see testListenerGetsUntaggedAccesses); primitive types not at all
		assertEquals(ImmutableSet.of(count, String.class, valueOf), constructs);
		assertTrue(uses.stream().allMatch(use -> use.getTags().isEmpty()));
	}

	@Test
	public void testAccessKinds() throws Exception {
		List<String> accesses = new ArrayList<>();
		ParserSettings settings = createSettings(access -> accesses.add(access.getKind() + " " + access.getConstruct() + " " + access.getArguments()))
			.minimumFieldAccessModifier(AccessModifier.PACKAGE_PRIVATE)
			.build();
		CodeParser parser = Parsers.createCodeParser(settings);
		String field = "int " + TestClass.class.getName() + ".size";
		String code = "size = 1; size += 2; size++; return size;";
		assertEquals(4, parser.evaluate(code, new TestClass()));
		assertEquals(Arrays.asList("WRITE " + field + " [1]",
			"READ " + field + " []", "WRITE " + field + " [3]",
			"READ " + field + " []", "WRITE " + field + " [4]",
			"READ " + field + " []"), accesses);
		List<String> uses = parser.getConstructs(code + " count(); String s;", new TestClass()).getUses().stream().map(use -> use.getStart() + " " + use.getKind()).collect(Collectors.toList());
		assertEquals(Arrays.asList("0 WRITE", "10 READ", "10 WRITE", "21 READ", "21 WRITE", "36 READ", "42 CALL", "51 REFERENCE"), uses);
	}

	@Test
	public void testAllowList() throws Exception {
		Set<Object> allowedConstructs = ImmutableSet.of(TestClass.class.getDeclaredMethod("count"));
		CodeParser parser = createParser(access -> {
			if (!allowedConstructs.contains(access.getConstruct())) {
				throw new SecurityException(access.getConstruct() + " is not allowed");
			}
		});
		TestClass testInstance = new TestClass();
		assertEquals(3, parser.evaluate("return count();", testInstance));
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate("int n = count(); deleteAll(); return n;", testInstance));
		assertInstanceOf(SecurityException.class, e.getCause());
		assertEquals(3, testInstance.count());
	}

	/**
	 * The called method may override the allowed one: in expressions under mixed and dynamic typing, {@code names.size()}
	 * calls {@code ArrayList.size()}. A tag on {@code List.size()} covers it.
	 */
	@ParameterizedTest
	@EnumSource(EvaluationMode.class)
	public void testAllowListByTag(EvaluationMode mode) throws Exception {
		ParserSettings settings = ParserSettingsBuilder.create()
			.evaluationMode(mode)
			.tag(List.class.getMethod("size"), "reading")
			.tagRelation("reading", "allowed")
			.accessListener(access -> {
				if (!access.getTags(true).contains("allowed")) {
					throw new SecurityException(access.getConstruct() + " is not allowed");
				}
			})
			.build();
		List<String> names = new ArrayList<>(Arrays.asList("a", "b"));
		Variables variables = Variables.create().createVariable("names", List.class, names, true);
		ParserBuilder builder = Parsers.createParserBuilder(settings).variables(variables);
		for (JavaParser parser : Arrays.asList(builder.createExpressionParser(), builder.createCodeParser())) {
			String end = parser instanceof CodeParser ? ";" : "";
			String start = parser instanceof CodeParser ? "return " : "";
			assertEquals(2, parser.evaluate(start + "names.size()" + end));
			EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate(start + "names.add(\"c\")" + end));
			assertInstanceOf(SecurityException.class, e.getCause());
			assertEquals(2, names.size());
		}
	}

	/**
	 * Access listeners are called during the execution, so a denied access is the only error in the list
	 */
	@Test
	public void testDeniedAccessIsListed() {
		CodeParser parser = createParser(access -> {
			if (access.getConstruct() instanceof Method && ((Method) access.getConstruct()).getName().equals("deleteAll")) {
				throw new SecurityException("deleteAll is not allowed");
			}
		});
		String code = "int n = count(); deleteAll();";
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate(code, new TestClass()));
		List<Diagnostic> errors = e.getErrors();
		assertEquals(1, errors.size(), errors::toString);
		Diagnostic error = errors.get(0);
		assertEquals(Diagnostic.Kind.EVALUATION, error.getKind());
		assertEquals(code.indexOf("deleteAll"), error.getStart());
		assertInstanceOf(SecurityException.class, error.getCause());
		assertSame(e.getCause(), error.getCause());
	}

	/**
	 * The user may think longer than the timeout. Afterwards, the script still has only the time that is left.
	 */
	@Test
	public void testListenerWaitsForUser() throws Exception {
		createParser(access -> {}).evaluate("count();", new TestClass());
		CodeParser parser = Parsers.createCodeParser(createSettings(access -> Thread.sleep(700)).timeout(Duration.ofMillis(500)).build());
		assertEquals(3, parser.evaluate("return count();", new TestClass()));
		assertThrows(ExecutionAbortedException.class, () -> parser.evaluate("count(); while (true) { }", new TestClass()));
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
		CodeParser parser = Parsers.createCodeParser(createSettings(access -> accessedConstructs.add(access.getConstruct()))
			.extension(replaceMethodCallHandler)
			.build());
		parser.evaluate(CODE, new TestClass());
		List<ConstructUse> uses = parser.getConstructs(CODE, new TestClass()).getUses();
		assertFalse(uses.stream().anyMatch(use -> isNodeClass(use.getConstruct())), uses::toString);
		assertFalse(accessedConstructs.stream().anyMatch(AccessListenerTest::isNodeClass), accessedConstructs::toString);
	}

	private static boolean isNodeClass(Object construct) {
		return construct instanceof Class && Node.class.isAssignableFrom((Class<?>) construct);
	}

	private static CodeParser createParser(AccessListener listener) {
		return Parsers.createCodeParser(createSettings(listener).build());
	}

	private static ParserSettingsBuilder createSettings(AccessListener listener) {
		return ParserSettingsBuilder.create()
			.minimumMethodAccessModifier(AccessModifier.PACKAGE_PRIVATE)
			.extension((grammar, resolver) -> resolver.accessListener(listener));
	}

	static class TestClass
	{
		private final List<String>	elements	= new ArrayList<>(Arrays.asList("a", "b", "c"));
		int							size;

		int count() {
			return elements.size();
		}

		void deleteAll() {
			elements.clear();
		}
	}
}
