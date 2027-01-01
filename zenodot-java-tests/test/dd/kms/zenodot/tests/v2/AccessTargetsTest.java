package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.access.Access;
import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.access.AccessTarget;
import dd.kms.zenodot.v2.core.access.ConstructUse;
import dd.kms.zenodot.v2.core.access.UnknownTarget;
import dd.kms.zenodot.v2.java.api.*;
import dd.kms.zenodot.v2.java.api.result.ConstructReport;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.api.tags.ClassMembers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.lang.reflect.Method;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Accesses whose effect depends on their arguments, e.g. {@code app.create(ScriptRunner.class)}
 */
public class AccessTargetsTest
{
	private final List<Access>	accesses	= new ArrayList<>();

	/**
	 * The constructs the report and the listener show, without classes that are only named
	 */
	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"app.create(Label.class);                                | App.create, Label                            | App.create, Label",
		"app.create((Label.class));                              | App.create, Label                            | App.create, Label",
		"app.create(ScriptRunner.class);                         | App.create, ScriptRunner critical            | App.create, ScriptRunner critical",
		// not known in advance
		"Class<?> c = Label.class; app.create(c);                | App.create, ? unknown target                 | App.create, Label",
		"app.create(true ? Label.class : ScriptRunner.class);    | App.create, ? unknown target                 | App.create, Label",
		"app.create(type);                                       | App.create, ? unknown target                 | App.create, ScriptRunner critical",
		// constant expressions
		"app.create(\"Label\");                                  | App.create, Label                            | App.create, Label",
		"app.create(\"Script\" + \"Runner\");                    | App.create, ScriptRunner critical            | App.create, ScriptRunner critical",
		"final String s = \"ScriptRunner\"; app.create(s);       | App.create, ScriptRunner critical            | App.create, ScriptRunner critical",
		"String s = \"ScriptRunner\"; app.create(s);             | App.create, ? unknown target                 | App.create, ScriptRunner critical",
		// the provider fails for an unknown name, also at runtime
		"app.create(\"Foo\");                                    | App.create, ? unknown target                 | App.create, ? unknown target",
		"app.create((String) null);                              | App.create, ? unknown target                 | App.create, ? unknown target",
		// overriding method
		"new SpecialApp().create(ScriptRunner.class);            | new SpecialApp, SpecialApp, SpecialApp.create, ScriptRunner critical | new SpecialApp, SpecialApp, SpecialApp.create, ScriptRunner critical",
		// several targets or none, and a variadic parameter
		"app.createAll(Label.class, ScriptRunner.class);         | App.createAll, Label, ScriptRunner critical  | App.createAll, Label, ScriptRunner critical",
		"app.createAll();                                        | App.createAll                                | App.createAll",
		"app.createAll(Label.class, type);                       | App.createAll, ? unknown target              | App.createAll, Label, ScriptRunner critical",
		// targets of targets
		"app.createSpecial(\"ScriptRunner\");                    | App.createSpecial, App.create, ScriptRunner critical | App.createSpecial, App.create, ScriptRunner critical",
		// method references and lambdas
		"java.util.Arrays.asList(ScriptRunner.class).forEach(c -> app.create(c)); | Arrays.asList, Iterable.forEach, App.create, ? unknown target | Arrays.asList, Iterable.forEach, App.create, ScriptRunner critical",
		// creating an object is an access to its class
		"new ScriptRunner();                                     | new ScriptRunner, ScriptRunner critical      | new ScriptRunner, ScriptRunner critical",
		"new SpecialRunner();                                    | new SpecialRunner, SpecialRunner critical    | new SpecialRunner, SpecialRunner critical",
		"Object o = new ScriptRunner[1];                          | ''                                           | ''",
		"ScriptRunner.class.getName();                           | Class.getName                                | Class.getName"
	})
	public void testTargets(String script, String expectedReport, String expectedAccesses) throws Exception {
		CodeParser parser = createParserBuilder().createCodeParser();
		ConstructReport report = parser.getConstructs(script);
		assertEquals(Collections.emptyList(), report.getErrors());
		List<ConstructUse> uses = report.getUses().stream().filter(use -> use.getKind() != AccessKind.REFERENCE).collect(Collectors.toList());
		assertEquals(expectedReport, uses.stream().map(AccessTargetsTest::describe).collect(Collectors.joining(", ")));
		assertEquals(!expectedReport.contains("?"), report.isComplete());
		assertEquals(expectedReport.contains("critical"), report.getTags().contains("critical"));
		try {
			parser.evaluate(script);
		} catch (EvaluationException e) {
			assertTrue(expectedAccesses.contains("?"), () -> e.toString());
		}
		assertEquals(expectedAccesses, accesses.stream().map(access -> describe(access.getUse())).collect(Collectors.joining(", ")));
	}

	@Test
	public void testMethodReference() throws Exception {
		String script = "java.util.function.Function<Class<?>, Object> f = app::create; f.apply(ScriptRunner.class);";
		CodeParser parser = createParserBuilder().createCodeParser();
		assertFalse(parser.getConstructs(script).isComplete());
		parser.evaluate(script);
		assertEquals(Arrays.asList("Function.apply", "App.create", "ScriptRunner critical"), accesses.stream().map(access -> describe(access.getUse())).collect(Collectors.toList()));
	}

	/**
	 * The value of a variable at the time of the check can be another one when the expression is evaluated
	 */
	@Test
	public void testReportDoesNotUseCurrentValues() throws Exception {
		for (EvaluationMode mode : EvaluationMode.values()) {
			ExpressionParser parser = createParserBuilder(createSettings().evaluationMode(mode)).createExpressionParser();
			ConstructReport report = parser.getConstructs("app.create(type)");
			assertFalse(report.isComplete(), mode.toString());
			assertTrue(report.getTags().contains(UnknownTarget.TAG), mode.toString());
			assertTrue(parser.getConstructs("app.create(Label.class)").isComplete(), mode.toString());
		}
	}

	@Test
	public void testCause() throws Exception {
		String script = "app.createSpecial(\"ScriptRunner\");";
		CodeParser parser = createParserBuilder().createCodeParser();
		parser.evaluate(script);
		Access last = accesses.get(2);
		assertSame(accesses.get(1), last.getCause());
		assertSame(accesses.get(0), last.getCause().getCause());
		assertNull(accesses.get(0).getCause());
		assertEquals(Collections.singletonList("ScriptRunner"), accesses.get(1).getArguments());
		assertInstanceOf(App.class, accesses.get(1).getInstance());
		assertEquals("app.createSpecial(\"ScriptRunner\")", last.getExpression());
		List<ConstructUse> uses = parser.getConstructs(script).getUses();
		ConstructUse lastUse = uses.get(uses.size() - 1);
		assertEquals(ScriptRunner.class, lastUse.getConstruct());
		assertEquals(App.class.getMethod("createSpecial", String.class), lastUse.getCause().getCause().getConstruct());
		assertEquals(accesses.get(0).getUse().getTextPosition().toString(), lastUse.getTextPosition().toString());
	}

	/**
	 * The listener decides before the call, and the script cannot catch its exception
	 */
	@Test
	public void testDeniedTarget() {
		App app = new App();
		CodeParser parser = createParserBuilder(createSettings().accessListener(access -> {
			if (access.getTags().contains("critical")) {
				throw new SecurityException("refused");
			}
		})).variables(Variables.create().createVariable("app", app, true)).createCodeParser();
		EvaluationException e = assertThrows(EvaluationException.class, () -> parser.evaluate("try { app.create(ScriptRunner.class); } catch (Throwable t) { }"));
		assertTrue(e.getMessage().contains("Access to " + ScriptRunner.class + " has been denied: refused"), e.getMessage());
		assertEquals(0, app.numCreated);
	}

	/**
	 * Zenodot does not deny a call with an unknown target. If the listener allows it, it is executed.
	 */
	@Test
	public void testFailingProvider() throws Exception {
		CodeParser parser = createParserBuilder(createSettings()
			.tagRelation(UnknownTarget.TAG, "security")
			.accessTargets(App.class.getMethod("count"), call -> {
				throw new IllegalStateException("bug");
			})).createCodeParser();
		assertEquals(0, parser.evaluate("return app.count();"));
		Access access = accesses.get(1);
		assertEquals("unknown target (The provider has failed: java.lang.IllegalStateException: bug)", access.getConstruct().toString());
		assertTrue(access.getTags(true).contains("security"));
		assertEquals("unknown target, assigned to " + access.getConstruct() + ", belongs to security", access.getTagAssignments().get(0).toString());
	}

	@Test
	public void testEndlessTargets() throws Exception {
		CodeParser parser = createParserBuilder(createSettings()
			.accessTargets(App.class.getMethod("count"), call -> Collections.singletonList(AccessTarget.callOn(call.getInstance(), call.getConstruct())))).createCodeParser();
		assertEquals(0, parser.evaluate("return app.count();"));
		assertEquals("unknown target (More than 10 nested targets)", accesses.get(accesses.size() - 1).getConstruct().toString());
	}

	/**
	 * A provider for fields and for several methods at the same time
	 */
	@Test
	public void testFieldsAndClassMembers() throws Exception {
		CodeParser parser = createParserBuilder(createSettings()
			.accessTargets(ClassMembers.all(Label.class), call -> call.getKind() == AccessKind.WRITE
				? Collections.singletonList(AccessTarget.write(call.getInstance(), "text", call.getArgument(0)))
				: Collections.singletonList(AccessTarget.read(call.getInstance(), "text")))).createCodeParser();
		parser.evaluate("label.text = \"a\"; String s = label.text;");
		assertEquals(Arrays.asList("WRITE:[a]", "WRITE text:[a]", "READ:[]", "READ text:[]"), accesses.stream()
			.map(access -> access.getKind() + (access.getConstruct() instanceof String ? " " + access.getConstruct() : "") + ":" + access.getArguments())
			.collect(Collectors.toList()));
	}

	private static String describe(ConstructUse use) {
		Object construct = use.getConstruct();
		String name = construct instanceof Class ? getName((Class<?>) construct)
			: construct instanceof Method ? getName(((Method) construct).getDeclaringClass()) + "." + ((Method) construct).getName()
			: construct instanceof java.lang.reflect.Constructor ? "new " + getName(((java.lang.reflect.Constructor<?>) construct).getDeclaringClass())
			: construct instanceof UnknownTarget ? "?"
			: construct.toString();
		return name + use.getTags().stream().map(tag -> " " + tag).collect(Collectors.joining());
	}

	private static String getName(Class<?> clazz) {
		return clazz.getEnclosingClass() == AccessTargetsTest.class ? clazz.getSimpleName() : clazz.getName().replaceFirst(".*\\.", "");
	}

	private ParserSettingsBuilder createSettings() {
		try {
			return ParserSettingsBuilder.create()
				.reportUnknownPackages(false)
				.importClasses(App.class, SpecialApp.class, Label.class, ScriptRunner.class, SpecialRunner.class)
				.tag(ScriptRunner.class, "critical")
				.accessTargets(App.class.getMethod("create", Class.class), call -> Collections.singletonList(AccessTarget.call(call.getArgument(0))))
				.accessTargets(App.class.getMethod("create", String.class), call -> Collections.singletonList(AccessTarget.call(App.getClass((String) call.getArgument(0)))))
				.accessTargets(App.class.getMethod("createAll", Class[].class), call -> Arrays.stream((Class<?>[]) call.getArgument(0)).map(AccessTarget::call).collect(Collectors.toList()))
				.accessTargets(App.class.getMethod("createSpecial", String.class), call ->
					Collections.singletonList(AccessTarget.callOn(call.getInstanceOrUnknown(), App.class.getMethod("create", String.class), call.getArgument(0))))
				.accessListener(accesses::add);
		} catch (NoSuchMethodException e) {
			throw new IllegalStateException(e);
		}
	}

	private ParserBuilder createParserBuilder() {
		return createParserBuilder(createSettings());
	}

	private ParserBuilder createParserBuilder(ParserSettingsBuilder settings) {
		Variables variables = Variables.create()
			.createVariable("app", new App(), true)
			.createVariable("label", new Label(), true)
			.createVariable("type", Class.class, ScriptRunner.class, true);
		return Parsers.createParserBuilder(settings.build()).variables(variables);
	}

	public static class App
	{
		private int	numCreated;

		static Class<?> getClass(String name) throws ClassNotFoundException {
			return Class.forName(AccessTargetsTest.class.getName() + "$" + name);
		}

		public Object create(Class<?> clazz) {
			numCreated++;
			return clazz;
		}

		public Object create(String name) throws ClassNotFoundException {
			return create(getClass(name));
		}

		public void createAll(Class<?>... classes) {
			numCreated += classes.length;
		}

		public Object createSpecial(String name) throws ClassNotFoundException {
			return create(name);
		}

		public int count() {
			return numCreated;
		}
	}

	public static class SpecialApp extends App
	{
		@Override
		public Object create(Class<?> clazz) {
			return super.create(clazz);
		}
	}

	public static class Label
	{
		public String	text;
	}

	public static class ScriptRunner {}

	public static class SpecialRunner extends ScriptRunner {}
}
