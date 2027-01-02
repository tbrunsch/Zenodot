package dd.kms.zenodot.tests.scripts;

import dd.kms.zenodot.tests.scripts.measurement.Project;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static dd.kms.zenodot.tests.scripts.ScriptCollection.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Executes the scripts in {@code resources/scripts} with Zenodot and, compiled by {@code javac}, with Java. Both results must be equal. The
 * {@code README.md} of this module describes the folders.
 */
public class ScriptCollectionTest
{
	private static final Locale	LOCALE		= Locale.getDefault();

	@TempDir
	static Path					directory;
	private static ClassLoader	classes;

	private final List<String>	questions	= new ArrayList<>();

	/**
	 * Creates up to three classes for each script: the script itself, its inputs, and the solution its result is compared with
	 */
	@BeforeAll
	public static void compileScripts() throws Exception {
		// for String.format() without a locale
		Locale.setDefault(Locale.ENGLISH);

		Map<String, String> sources = new LinkedHashMap<>();
		for (String script : getScripts()) {
			String className = getClassName("Script", script);
			sources.put(className, JavaSource.create(className, IMPORTS, getInputs(script), read(script)));
			sources.put(getClassName("Inputs", script), createInputsSource(script));
			if (isTask(script)) {
				sources.put(getSolutionName(script), read(script.replace("zenodot/", "solutions/")));
			}
		}
		classes = JavaCompilation.compile(sources, directory);
	}

	@AfterAll
	public static void restoreLocale() {
		Locale.setDefault(LOCALE);
	}

	@ParameterizedTest
	@MethodSource("dd.kms.zenodot.tests.scripts.ScriptCollection#getScripts")
	public void testScript(String script) throws Exception {
		Object result = createParser(script).evaluate(read(script));
		Object javaResult = classes.loadClass(getClassName("Script", script)).getMethod("run").invoke(null);
		assertEquals(javaResult, result);
		assertEquals(javaResult.getClass(), result.getClass());
		assertEquals("[]", questions.toString());
		if (isTask(script)) {
			Object solution = solve(script);
			assertTrue(Results.areEqual(solution, result), () -> "Expected " + solution + ", but was " + result);
		}
	}

	/**
	 * Scripts that use something Zenodot does not support. If one of them runs, move it to the folder {@code examples}.
	 */
	@ParameterizedTest
	@MethodSource("dd.kms.zenodot.tests.scripts.ScriptCollection#getUnsupportedScripts")
	public void testUnsupported(String script) throws Exception {
		ParseException e = assertThrows(ParseException.class, () -> createParser(script).evaluate(read(script)));
		assertTrue(e.getMessage().contains(" declarations are not supported."), e.getMessage());
	}

	private CodeParser createParser(String script) throws Exception {
		return Parsers.createParserBuilder(createSettings()
			.timeout(Duration.ofSeconds(30))
			.accessListener(access -> {
				if (access.getTags(true).contains("security")) {
					questions.add(access.toString());
				}
			})
			.build()).variables(createVariables(classes, script)).createCodeParser();
	}

	private static Object solve(String script) throws Exception {
		Class<?> solution = classes.loadClass(getSolutionName(script));
		Method method = Arrays.stream(solution.getMethods()).filter(m -> m.getName().equals("solve")).findFirst().get();
		Object inputs = createInputs(classes, script);
		List<Object> arguments = new ArrayList<>();
		for (Field field : inputs.getClass().getFields()) {
			// the solutions for the tasks with the JDK have no parameter for the project
			if (field.getType() != Project.class || Arrays.asList(method.getParameterTypes()).contains(Project.class)) {
				arguments.add(field.get(inputs));
			}
		}
		return method.invoke(null, arguments.toArray());
	}

	/**
	 * @return e.g. "Task1" for "zenodot/01-customer-order-totals.txt", the class name in the solution
	 */
	private static String getSolutionName(String script) {
		return "Task" + Integer.parseInt(script.replaceAll("\\D", ""));
	}
}
