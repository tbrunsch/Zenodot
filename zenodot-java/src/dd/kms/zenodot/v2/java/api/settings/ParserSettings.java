package dd.kms.zenodot.v2.java.api.settings;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.api.ZenodotExtension;
import dd.kms.zenodot.v2.java.common.AccessModifier;
import dd.kms.zenodot.v2.java.impl.interpreter.ResolverConfiguration;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Immutable settings of a parser, which several parsers and threads can share. Create them with {@link ParserSettingsBuilder}.
 */
public final class ParserSettings
{
	private final EvaluationMode			evaluationMode;
	private final CompletionMode			completionMode;
	private final Imports					imports;
	private final Optional<Duration>		timeout;
	private final AccessModifier			minimumFieldAccessModifier;
	private final AccessModifier			minimumMethodAccessModifier;
	private final boolean					considerAllClassesForClassCompletions;
	private final boolean					reportUnknownPackages;
	private final List<ZenodotExtension>	extensions;
	@Nullable
	private ResolverConfiguration			configuration;

	ParserSettings(EvaluationMode evaluationMode, CompletionMode completionMode, Imports imports, Optional<Duration> timeout, AccessModifier minimumFieldAccessModifier, AccessModifier minimumMethodAccessModifier, boolean considerAllClassesForClassCompletions, boolean reportUnknownPackages, List<ZenodotExtension> extensions) {
		this.evaluationMode = evaluationMode;
		this.completionMode = completionMode;
		this.imports = imports;
		this.timeout = timeout;
		this.minimumFieldAccessModifier = minimumFieldAccessModifier;
		this.minimumMethodAccessModifier = minimumMethodAccessModifier;
		this.considerAllClassesForClassCompletions = considerAllClassesForClassCompletions;
		this.reportUnknownPackages = reportUnknownPackages;
		this.extensions = ImmutableList.copyOf(extensions);
	}

	public EvaluationMode getEvaluationMode() {
		return evaluationMode;
	}

	public CompletionMode getCompletionMode() {
		return completionMode;
	}

	public Imports getImports() {
		return imports;
	}

	/**
	 * See {@link ParserSettingsBuilder#timeout(Duration)}
	 */
	public Optional<Duration> getTimeout() {
		return timeout;
	}

	public AccessModifier getMinimumFieldAccessModifier() {
		return minimumFieldAccessModifier;
	}

	public AccessModifier getMinimumMethodAccessModifier() {
		return minimumMethodAccessModifier;
	}

	/**
	 * If true, then class completions also suggest classes that are neither imported nor in an imported
	 * package. They are inserted with their fully qualified name.
	 */
	public boolean isConsiderAllClassesForClassCompletions() {
		return considerAllClassesForClassCompletions;
	}

	/**
	 * See {@link ParserSettingsBuilder#reportUnknownPackages(boolean)}
	 */
	public boolean isReportUnknownPackages() {
		return reportUnknownPackages;
	}

	public List<ZenodotExtension> getExtensions() {
		return extensions;
	}

	/**
	 * Internal: what the extensions have configured. It is created when the first parser with these settings is created,
	 * and shared by all of them.
	 */
	public synchronized ResolverConfiguration getConfiguration() {
		if (configuration == null) {
			configuration = new ResolverConfiguration(this);
		}
		return configuration;
	}
}
