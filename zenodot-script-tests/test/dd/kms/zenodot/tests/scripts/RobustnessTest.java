package dd.kms.zenodot.tests.scripts;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.parser.Diagnostic;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.ExecutionAbortedException;
import dd.kms.zenodot.v2.java.api.ParseException;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.SemanticException;
import dd.kms.zenodot.v2.java.api.SyntaxException;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
import java.util.Queue;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.LongAdder;

import static dd.kms.zenodot.tests.scripts.ScriptCollection.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Executes the scripts of the collection with random changes (see {@link ScriptChange}). Each one must end in one of three ways: with a
 * {@link ParseException} whose positions are inside the text, with a normal result, or with an abort by the timeout. The
 * {@code README.md} of this module describes the system properties.
 */
public class RobustnessTest
{
	private static final int			CHANGES_PER_SCRIPT	= Integer.getInteger("robustness.changes", 44);
	private static final int			JAVAC_PER_SCRIPT	= Integer.getInteger("robustness.javac", 0);
	private static final long			SEED				= Long.getLong("robustness.seed", 1);
	private static final int			THREADS				= Integer.getInteger("robustness.threads", 4);
	private static final Duration		TOLERANCE			= Duration.ofMillis(Long.getLong("robustness.tolerance", 10_000));
	private static final String			REPORT				= System.getProperty("robustness.report");

	private static final Duration		TIMEOUT				= Duration.ofSeconds(1);

	// nothing in the scripts justifies that a check takes long, so its timeout must never be exceeded
	private static final Duration		CHECK_TIMEOUT		= Duration.ofSeconds(10);

	private static final Locale			LOCALE				= Locale.getDefault();
	private static final ParserSettings	CHECK_SETTINGS		= createSettings(CHECK_TIMEOUT);
	private static final ParserSettings	SETTINGS			= createSettings(TIMEOUT);

	@TempDir
	static Path							directory;
	private static ClassLoader			classes;

	private final Map<String, LongAdder>	counts			= new ConcurrentSkipListMap<>();
	private final Queue<String>				failures		= new ConcurrentLinkedQueue<>();
	private final Queue<String>				details			= new ConcurrentLinkedQueue<>();

	@BeforeAll
	public static void compileInputs() throws Exception {
		Locale.setDefault(Locale.ENGLISH);
		Map<String, String> sources = new LinkedHashMap<>();
		for (String script : getScripts()) {
			sources.put(getClassName("Inputs", script), createInputsSource(script));
		}
		classes = JavaCompilation.compile(sources, directory);

		// loads the classes, so that this does not count for the timeout
		ParserSettings settings = createSettings(Duration.ofSeconds(30));
		for (String script : getScripts()) {
			createParser(settings, script).evaluate(read(script));
		}
	}

	@AfterAll
	public static void restoreLocale() {
		Locale.setDefault(LOCALE);
	}

	@Test
	public void testChangedScripts() throws Exception {
		ExecutorService executor = Executors.newFixedThreadPool(THREADS, runnable -> {
			Thread thread = new Thread(runnable);
			// a run that never ends must not keep the JVM alive
			thread.setDaemon(true);
			return thread;
		});
		try {
			Map<ScriptChange, Future<?>> runs = new LinkedHashMap<>();
			for (String script : getScripts()) {
				String text = read(script);
				for (int i = 0; i < CHANGES_PER_SCRIPT; i++) {
					ScriptChange change = ScriptChange.create(script, text, i, SEED);
					boolean compareWithJavac = i < JAVAC_PER_SCRIPT;
					runs.put(change, executor.submit(() -> {
						check(change, compareWithJavac);
						return null;
					}));
				}
			}
			for (Map.Entry<ScriptChange, Future<?>> run : runs.entrySet()) {
				waitFor(run.getKey(), run.getValue());
			}
		} finally {
			executor.shutdownNow();
		}
		if (REPORT != null) {
			writeReport(Paths.get(REPORT));
		}
		assertTrue(failures.isEmpty(), () -> failures.size() + " failures with seed " + SEED + ":\n" + String.join("\n", failures));
	}

	/**
	 * The runs end about in the order in which they have been started, and each one calls five functions. So this limit is only exceeded if a
	 * run hangs.
	 */
	private static void waitFor(ScriptChange change, Future<?> run) throws Exception {
		try {
			run.get(5 * (CHECK_TIMEOUT.toMillis() + TOLERANCE.toMillis()), TimeUnit.MILLISECONDS);
		} catch (TimeoutException e) {
			StringBuilder message = new StringBuilder("Does not end with seed " + SEED + ": " + change);
			Thread.getAllStackTraces().forEach((thread, stackTrace) -> {
				if (thread.getName().startsWith("pool-")) {
					message.append("\n\n").append(thread.getName()).append("\n  ").append(Arrays.stream(stackTrace).limit(40).map(String::valueOf).reduce((a, b) -> a + "\n  " + b).orElse(""));
				}
			});
			fail(message.toString());
		}
	}

	private void check(ScriptChange change, boolean compareWithJavac) throws Exception {
		String text = change.getText();
		int caretPosition = change.getPosition();
		CodeParser checkParser = createParser(CHECK_SETTINGS, change.getScript());

		ParseException error = call("compile", change, CHECK_TIMEOUT, () -> checkParser.compile(text));
		call("getConstructs", change, CHECK_TIMEOUT, () -> checkParser.getConstructs(text));
		call("getCompletions", change, CHECK_TIMEOUT, () -> checkParser.getCompletions(text, caretPosition));
		call("getExecutableArgumentInfo", change, CHECK_TIMEOUT, () -> checkParser.getExecutableArgumentInfo(text, caretPosition));

		count(change.getKind() + ": " + (error == null ? "accepted" : "rejected"));
		if (error == null) {
			CodeParser parser = createParser(SETTINGS, change.getScript());
			ParseException evaluationError = call("evaluate", change, TIMEOUT, () -> parser.evaluate(text));
			count("executed: " + (evaluationError == null ? "result" : evaluationError.getClass().getSimpleName()));
			if (evaluationError instanceof SyntaxException || evaluationError instanceof SemanticException && !isMissingResult(evaluationError)) {
				failures.add("Found only during the execution: " + change + "\n\t" + toLine(evaluationError.getMessage()));
			}
		} else if (!change.getKind().isCutOff()) {
			int distance = getLine(text, error.getPosition()) - getLine(text, caretPosition);
			count("first error, lines behind the change: " + (distance < 0 ? "before" : distance <= 1 ? String.valueOf(distance) : "more"));
			if (distance < 0 || distance > 1) {
				details.add("DISTANCE " + distance + "\t" + change + "\t" + toLine(error.getMessage()));
			}
		}
		if (compareWithJavac) {
			compareWithJavac(change, error);
		}
	}

	/**
	 * The check before the execution does not find a method whose end can be reached
	 */
	private static boolean isMissingResult(ParseException e) {
		return e.getMessage().endsWith("ended without returning a value");
	}

	/**
	 * Zenodot skips some checks of Java on purpose, but every valid Java script must run. {@link JavaSource} moves imports to the start, so
	 * {@code javac} cannot tell whether they are in the wrong place.
	 */
	private void compareWithJavac(ScriptChange change, @Nullable ParseException error) throws Exception {
		String javaError = getJavaError(change);
		count("javac " + (javaError == null ? "accepts" : "rejects") + ", Zenodot " + (error == null ? "accepts" : "rejects"));
		if (javaError == null && error != null && !error.getMessage().endsWith("Imports must be at the start of the script")) {
			failures.add("Only rejected by Zenodot: " + change + "\n\t" + toLine(error.getMessage()));
		} else if (javaError != null && error == null) {
			details.add("ONLY JAVAC REJECTS\t" + change + "\t" + toLine(javaError));
		}
	}

	@Nullable
	private static String getJavaError(ScriptChange change) throws Exception {
		String source;
		try {
			source = JavaSource.create("Script", IMPORTS, getInputs(change.getScript()), change.getText());
		} catch (StringIndexOutOfBoundsException e) {
			return "string without end";
		}
		return JavaCompilation.getError("Script", source);
	}

	/**
	 * @return the exception if the text has been rejected or its execution has failed
	 */
	@Nullable
	private ParseException call(String function, ScriptChange change, Duration timeout, Callable<?> callable) {
		ParseException exception = null;
		long start = System.nanoTime();
		try {
			callable.call();
		} catch (ParseException e) {
			exception = e;
			checkException(function, change, e);
		} catch (Throwable t) {
			addFailure(function, change, t);
		}
		Duration duration = Duration.ofNanos(System.nanoTime() - start);
		if (duration.compareTo(timeout.plus(TOLERANCE)) > 0) {
			failures.add(function + " ended only after " + duration.toMillis() + " ms: " + change);
		}
		return exception;
	}

	private void checkException(String function, ScriptChange change, ParseException e) {
		int length = change.getText().length();
		boolean isValid = !e.getErrors().isEmpty() && e.getPosition() >= 0 && e.getPosition() <= length;
		for (Diagnostic error : e.getErrors()) {
			isValid &= 0 <= error.getStart() && error.getStart() <= error.getEnd() && error.getEnd() <= length;
		}
		if (!isValid) {
			failures.add(function + " reports a position outside of the text: " + change + "\n\t" + toLine(e.getMessage()) + " " + e.getErrors());
		}
		boolean isExecution = function.equals("evaluate");
		if (e instanceof ExecutionAbortedException) {
			details.add("ABORTED " + function + "\t" + change + "\t" + toLine(e.getMessage()));
			if (!isExecution) {
				failures.add(function + " has been aborted: " + change);
			}
		}
		if (isInternalError(e)) {
			addFailure(function, change, e);
		}
	}

	/**
	 * Zenodot uses these exceptions for states that should be impossible. A script can only get them from a method of Java.
	 */
	private static boolean isInternalError(ParseException e) {
		Throwable cause = e.getCause();
		if (cause == null) {
			return e.getMessage().toLowerCase(Locale.ENGLISH).contains("internal error");
		}
		boolean isSuspicious = cause instanceof IllegalStateException || cause instanceof AssertionError;
		return isSuspicious && cause.getStackTrace().length > 0 && cause.getStackTrace()[0].getClassName().startsWith("dd.kms.zenodot.v2.");
	}

	private void addFailure(String function, ScriptChange change, Throwable t) {
		Throwable origin = t instanceof ParseException ? t.getCause() : t;
		StringBuilder message = new StringBuilder(function + " fails with an internal exception: " + change + "\n\t" + toLine(t.toString()));
		if (origin != null) {
			Arrays.stream(origin.getStackTrace()).limit(8).forEach(element -> message.append("\n\t\t").append(element));
		}
		failures.add(message.toString());
	}

	private void count(String key) {
		counts.computeIfAbsent(key, k -> new LongAdder()).increment();
	}

	private void writeReport(Path file) throws Exception {
		List<String> lines = new ArrayList<>();
		lines.add("seed " + SEED + ", changes " + CHANGES_PER_SCRIPT * getScripts().size() + ", with javac " + Math.min(CHANGES_PER_SCRIPT, JAVAC_PER_SCRIPT) * getScripts().size() + ", failures " + failures.size());
		counts.forEach((key, count) -> lines.add(count + "\t" + key));
		lines.addAll(failures);
		lines.addAll(details);
		Files.write(file, lines, StandardCharsets.UTF_8);
	}

	private static ParserSettings createSettings(Duration timeout) {
		return ScriptCollection.createSettings()
			.timeout(timeout)
			.accessListener(access -> {
				if (access.getTags(true).contains("security")) {
					throw new SecurityException("A changed script must not do this: " + access);
				}
			})
			.build();
	}

	private static CodeParser createParser(ParserSettings settings, String script) throws Exception {
		return Parsers.createParserBuilder(settings).variables(createVariables(classes, script)).createCodeParser();
	}

	private static int getLine(String text, int position) {
		return (int) text.substring(0, position).chars().filter(c -> c == '\n').count();
	}

	private static String toLine(String message) {
		return message.replaceAll("\\s+", " ");
	}
}
