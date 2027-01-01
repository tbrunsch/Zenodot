package dd.kms.zenodot.tests.scripts;

import dd.kms.zenodot.tests.scripts.measurement.Channel;
import dd.kms.zenodot.tests.scripts.measurement.ChannelFilter;
import dd.kms.zenodot.tests.scripts.measurement.Group;
import dd.kms.zenodot.tests.scripts.measurement.MeasurementTags;
import dd.kms.zenodot.tests.scripts.measurement.Project;
import dd.kms.zenodot.tests.scripts.measurement.SampleProject;
import dd.kms.zenodot.tests.scripts.measurement.Statistics;
import dd.kms.zenodot.tests.scripts.measurement.Unit;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.types.JavaTypes;
import dd.kms.zenodot.v2.tagfiles.JavaTagFile;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Executes the scripts in {@code resources/scripts} with Zenodot and, compiled by {@code javac}, with Java. Both results must be equal. The
 * {@code README.md} of this module describes the folders.
 */
public class ScriptCollectionTest
{
	private static final List<String>	PACKAGES	= Arrays.asList("java.util", "java.util.function", "java.util.stream", "java.math", "java.time", "java.text");
	private static final List<Class<?>>	CLASSES		= Arrays.asList(Project.class, Group.class, Channel.class, Unit.class, Statistics.class, ChannelFilter.class);
	private static final Locale			LOCALE		= Locale.getDefault();

	@TempDir
	static Path							directory;
	private static ClassLoader			classes;

	private final List<String>			questions	= new ArrayList<>();

	/**
	 * Creates up to three classes for each script: the script itself, its inputs, and the solution its result is compared with
	 */
	@BeforeAll
	public static void compileScripts() throws Exception {
		// for String.format() without a locale
		Locale.setDefault(Locale.ENGLISH);

		String imports = PACKAGES.stream().map(name -> "import " + name + ".*;\n").collect(Collectors.joining())
			+ CLASSES.stream().map(clazz -> "import " + clazz.getName() + ";\n").collect(Collectors.joining());
		Map<String, String> sources = new LinkedHashMap<>();
		for (String script : getScripts()) {
			List<String> inputs = getInputs(script);
			String className = getClassName("Script", script);
			sources.put(className, JavaSource.create(className, imports, inputs, read(script)));
			String fields = inputs.stream().map(input -> "public " + input + "\n").collect(Collectors.joining());
			sources.put(getClassName("Inputs", script), imports + "public class " + getClassName("Inputs", script) + " {\n" + fields + "}\n");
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
	@MethodSource("getScripts")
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
	@MethodSource("getUnsupportedScripts")
	public void testUnsupported(String script) throws Exception {
		ParseException e = assertThrows(ParseException.class, () -> createParser(script).evaluate(read(script)));
		assertTrue(e.getMessage().contains(" declarations are not supported."), e.getMessage());
	}

	private CodeParser createParser(String script) throws Exception {
		Variables variables = Variables.create();
		if (isTask(script)) {
			Object inputs = createInputs(script);
			for (Field field : inputs.getClass().getFields()) {
				variables.createVariable(field.getName(), JavaTypes.of(field.getGenericType()), field.get(inputs), false);
			}
		}
		return Parsers.createParserBuilder(ParserSettingsBuilder.create()
			.importPackages(PACKAGES)
			.importClasses(CLASSES)
			.timeout(Duration.ofSeconds(30))
			.extension(JavaTagFile.jdk())
			.extension(JavaTagFile.zenodot())
			.extension(MeasurementTags.load())
			.accessListener(access -> {
				if (access.getTags(true).contains("security")) {
					questions.add(access.toString());
				}
			})
			.build()).variables(variables).createCodeParser();
	}

	private static Object solve(String script) throws Exception {
		Class<?> solution = classes.loadClass(getSolutionName(script));
		Method method = Arrays.stream(solution.getMethods()).filter(m -> m.getName().equals("solve")).findFirst().get();
		Object inputs = createInputs(script);
		List<Object> arguments = new ArrayList<>();
		for (Field field : inputs.getClass().getFields()) {
			// the solutions for the tasks with the JDK have no parameter for the project
			if (field.getType() != Project.class || Arrays.asList(method.getParameterTypes()).contains(Project.class)) {
				arguments.add(field.get(inputs));
			}
		}
		return method.invoke(null, arguments.toArray());
	}

	private static Object createInputs(String script) throws Exception {
		return classes.loadClass(getClassName("Inputs", script)).getConstructor().newInstance();
	}

	private static List<String> getInputs(String script) throws Exception {
		List<String> inputs = new ArrayList<>();
		if (isTask(script)) {
			inputs.add("Project project = " + SampleProject.class.getName() + ".create();");
			Arrays.stream(read(script.replace("zenodot/", "inputs/")).split("\n")).filter(line -> !line.isEmpty()).forEach(inputs::add);
		}
		return inputs;
	}

	static List<String> getScripts() throws Exception {
		List<String> scripts = new ArrayList<>(list("zenodot"));
		scripts.addAll(list("examples"));
		return scripts;
	}

	static List<String> getUnsupportedScripts() throws Exception {
		return list("unsupported");
	}

	private static boolean isTask(String script) {
		return script.startsWith("zenodot/");
	}

	/**
	 * @return e.g. "Script_zenodot_01" for "zenodot/01-customer-order-totals.txt"
	 */
	private static String getClassName(String prefix, String script) {
		return prefix + "_" + script.replaceAll("/(\\d+).*", "_$1");
	}

	/**
	 * @return e.g. "Task1" for "zenodot/01-customer-order-totals.txt", the class name in the solution
	 */
	private static String getSolutionName(String script) {
		return "Task" + Integer.parseInt(script.replaceAll("\\D", ""));
	}

	private static List<String> list(String folder) throws Exception {
		try (Stream<Path> files = Files.list(getRoot().resolve(folder))) {
			return files.map(file -> folder + "/" + file.getFileName()).sorted().collect(Collectors.toList());
		}
	}

	private static String read(String file) throws Exception {
		return new String(Files.readAllBytes(getRoot().resolve(file)), StandardCharsets.UTF_8).replace("\r", "");
	}

	private static Path getRoot() throws Exception {
		return Paths.get(ScriptCollectionTest.class.getResource("/scripts").toURI());
	}
}
