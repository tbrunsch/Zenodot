package dd.kms.zenodot.tests.scripts;

import dd.kms.zenodot.tests.scripts.measurement.Channel;
import dd.kms.zenodot.tests.scripts.measurement.ChannelFilter;
import dd.kms.zenodot.tests.scripts.measurement.Group;
import dd.kms.zenodot.tests.scripts.measurement.MeasurementTags;
import dd.kms.zenodot.tests.scripts.measurement.Project;
import dd.kms.zenodot.tests.scripts.measurement.SampleProject;
import dd.kms.zenodot.tests.scripts.measurement.Statistics;
import dd.kms.zenodot.tests.scripts.measurement.Unit;
import dd.kms.zenodot.v2.core.access.TagFileException;
import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.ZenodotExtension;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.types.JavaTypes;
import dd.kms.zenodot.v2.tagfiles.JavaTagFile;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The scripts in {@code resources/scripts} and what they need to run: imports, variables and security tags
 */
final class ScriptCollection
{
	private static final List<String>			PACKAGES	= Arrays.asList("java.util", "java.util.function", "java.util.stream", "java.math", "java.time", "java.text");
	private static final List<Class<?>>			CLASSES		= Arrays.asList(Project.class, Group.class, Channel.class, Unit.class, Statistics.class, ChannelFilter.class);

	// loading the tags for the JDK takes longer than most scripts
	private static final List<ZenodotExtension>	TAGS		= loadTags();

	/**
	 * The imports of {@link #createSettings()} as Java code
	 */
	static final String							IMPORTS		= PACKAGES.stream().map(name -> "import " + name + ".*;\n").collect(Collectors.joining())
		+ CLASSES.stream().map(clazz -> "import " + clazz.getName() + ";\n").collect(Collectors.joining());

	private static List<ZenodotExtension> loadTags() {
		try {
			return Arrays.asList(JavaTagFile.jdk(), JavaTagFile.zenodot(), MeasurementTags.load());
		} catch (TagFileException e) {
			throw new ExceptionInInitializerError(e);
		}
	}

	static ParserSettingsBuilder createSettings() {
		ParserSettingsBuilder builder = ParserSettingsBuilder.create().importPackages(PACKAGES).importClasses(CLASSES);
		TAGS.forEach(builder::extension);
		return builder;
	}

	/**
	 * @return e.g. "zenodot/01-customer-order-totals.txt" and "examples/01-statistics.txt"
	 */
	static List<String> getScripts() throws Exception {
		List<String> scripts = new ArrayList<>(list("zenodot"));
		scripts.addAll(list("examples"));
		return scripts;
	}

	static List<String> getUnsupportedScripts() throws Exception {
		return list("unsupported");
	}

	static boolean isTask(String script) {
		return script.startsWith("zenodot/");
	}

	/**
	 * @return e.g. "Script_zenodot_01" for "zenodot/01-customer-order-totals.txt"
	 */
	static String getClassName(String prefix, String script) {
		return prefix + "_" + script.replaceAll("/(\\d+).*", "_$1");
	}

	/**
	 * @return the declarations of the variables given to the script, e.g. {@code int limit = 3;}
	 */
	static List<String> getInputs(String script) throws Exception {
		List<String> inputs = new ArrayList<>();
		if (isTask(script)) {
			inputs.add("Project project = " + SampleProject.class.getName() + ".create();");
			Arrays.stream(read(script.replace("zenodot/", "inputs/")).split("\n")).filter(line -> !line.isEmpty()).forEach(inputs::add);
		}
		return inputs;
	}

	/**
	 * @return	the source code of a class with a field for each variable given to the script. Its name is
	 * 			{@code getClassName("Inputs", script)}.
	 */
	static String createInputsSource(String script) throws Exception {
		String fields = getInputs(script).stream().map(input -> "public " + input + "\n").collect(Collectors.joining());
		return IMPORTS + "public class " + getClassName("Inputs", script) + " {\n" + fields + "}\n";
	}

	/**
	 * @param classes	contains the class of {@link #createInputsSource}
	 * @return			an object with new values for each call, because a script may modify them
	 */
	static Object createInputs(ClassLoader classes, String script) throws Exception {
		return classes.loadClass(getClassName("Inputs", script)).getConstructor().newInstance();
	}

	static Variables createVariables(ClassLoader classes, String script) throws Exception {
		Variables variables = Variables.create();
		if (!isTask(script)) {
			return variables;
		}
		Object inputs = createInputs(classes, script);
		for (Field field : inputs.getClass().getFields()) {
			variables.createVariable(field.getName(), JavaTypes.of(field.getGenericType()), field.get(inputs), false);
		}
		return variables;
	}

	static String read(String file) throws Exception {
		return new String(Files.readAllBytes(getRoot().resolve(file)), StandardCharsets.UTF_8).replace("\r", "");
	}

	private static List<String> list(String folder) throws Exception {
		try (Stream<Path> files = Files.list(getRoot().resolve(folder))) {
			return files.map(file -> folder + "/" + file.getFileName()).sorted().collect(Collectors.toList());
		}
	}

	private static Path getRoot() throws Exception {
		return Paths.get(ScriptCollection.class.getResource("/scripts").toURI());
	}
}
