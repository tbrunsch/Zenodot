package dd.kms.zenodot.tests.scripts;

import dd.kms.zenodot.v2.core.common.Nullable;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.FileObject;
import javax.tools.ForwardingJavaFileManager;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileManager;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Compiles classes with {@code javac} and loads them
 */
final class JavaCompilation
{
	// reads the JDK only once per thread, which takes longer than compiling a script
	private static final ThreadLocal<JavaFileManager>	FILE_MANAGER	= ThreadLocal.withInitial(() -> getCompiler().getStandardFileManager(null, null, null));

	/**
	 * @param sources	the source code for each class name. All classes are compiled at once, because this is much faster.
	 */
	static ClassLoader compile(Map<String, String> sources, Path directory) throws Exception {
		JavaCompiler compiler = getCompiler();
		List<JavaFileObject> files = new ArrayList<>();
		sources.forEach((className, source) -> files.add(new SourceFile(className, source)));
		List<String> options = Arrays.asList("-proc:none", "-nowarn", "-d", directory.toString(), "-cp", System.getProperty("java.class.path"));
		DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
		if (!compiler.getTask(null, null, diagnostics, options, null, files).call()) {
			StringBuilder message = new StringBuilder("javac rejects the scripts:");
			for (Diagnostic<? extends JavaFileObject> diagnostic : diagnostics.getDiagnostics()) {
				if (diagnostic.getKind() == Diagnostic.Kind.ERROR) {
					message.append('\n').append(diagnostic.toString()).append(diagnostic.getMessage(Locale.ENGLISH));
				}
			}
			throw new IllegalArgumentException(message.toString());
		}
		return new URLClassLoader(new URL[]{ directory.toUri().toURL() }, JavaCompilation.class.getClassLoader());
	}

	/**
	 * Checks a class without writing it anywhere
	 *
	 * @return	the first error or {@code null} if the class is valid
	 */
	@Nullable
	static String getError(String className, String source) {
		JavaCompiler compiler = getCompiler();
		DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
		JavaFileManager fileManager = new ForwardingJavaFileManager<JavaFileManager>(FILE_MANAGER.get()) {
			@Override
			public JavaFileObject getJavaFileForOutput(Location location, String name, JavaFileObject.Kind kind, FileObject sibling) {
				return new ClassFile(name);
			}
		};
		List<String> options = Arrays.asList("-proc:none", "-nowarn", "-cp", System.getProperty("java.class.path"));
		compiler.getTask(null, fileManager, diagnostics, options, null, Collections.singletonList(new SourceFile(className, source))).call();
		return diagnostics.getDiagnostics().stream()
			.filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR)
			.map(diagnostic -> diagnostic.getCode() + ": " + diagnostic.getMessage(Locale.ENGLISH))
			.findFirst()
			.orElse(null);
	}

	private static JavaCompiler getCompiler() {
		JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
		if (compiler == null) {
			throw new IllegalStateException("The tests need a JDK, because they compile the scripts with javac");
		}
		return compiler;
	}

	private static class ClassFile extends SimpleJavaFileObject
	{
		ClassFile(String className) {
			super(URI.create("string:///" + className.replace('.', '/') + ".class"), Kind.CLASS);
		}

		@Override
		public OutputStream openOutputStream() {
			return new ByteArrayOutputStream();
		}
	}

	private static class SourceFile extends SimpleJavaFileObject
	{
		private final String	source;

		SourceFile(String className, String source) {
			super(URI.create("string:///" + className + ".java"), Kind.SOURCE);
			this.source = source;
		}

		@Override
		public CharSequence getCharContent(boolean ignoreEncodingErrors) {
			return source;
		}
	}
}
