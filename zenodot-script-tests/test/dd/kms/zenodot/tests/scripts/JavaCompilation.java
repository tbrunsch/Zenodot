package dd.kms.zenodot.tests.scripts;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Compiles classes with {@code javac} and loads them
 */
final class JavaCompilation
{
	/**
	 * @param sources	the source code for each class name. All classes are compiled at once, because this is much faster.
	 */
	static ClassLoader compile(Map<String, String> sources, Path directory) throws Exception {
		JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
		if (compiler == null) {
			throw new IllegalStateException("The tests need a JDK, because they compile the scripts with javac");
		}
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
