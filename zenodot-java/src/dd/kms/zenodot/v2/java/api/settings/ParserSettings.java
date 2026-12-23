package dd.kms.zenodot.v2.java.api.settings;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.eval.ExecutionLimits;
import dd.kms.zenodot.v2.java.api.ZenodotExtension;
import dd.kms.zenodot.v2.java.common.AccessModifier;
import dd.kms.zenodot.v2.java.impl.interpreter.ResolverConfiguration;

import java.util.List;

/**
 * Immutable settings of a parser, which several parsers and threads can share. Create them with {@link ParserSettingsBuilder}.
 */
public final class ParserSettings
{
	private final EvaluationMode			evaluationMode;
	private final CompletionMode			completionMode;
	private final Imports					imports;
	private final ExecutionLimits			executionLimits;
	private final AccessModifier			minimumFieldAccessModifier;
	private final AccessModifier			minimumMethodAccessModifier;
	private final boolean					considerAllClassesForClassCompletions;
	private final List<ZenodotExtension>	extensions;
	@Nullable
	private ResolverConfiguration			configuration;

	ParserSettings(EvaluationMode evaluationMode, CompletionMode completionMode, Imports imports, ExecutionLimits executionLimits, AccessModifier minimumFieldAccessModifier, AccessModifier minimumMethodAccessModifier, boolean considerAllClassesForClassCompletions, List<ZenodotExtension> extensions) {
		this.evaluationMode = evaluationMode;
		this.completionMode = completionMode;
		this.imports = imports;
		this.executionLimits = executionLimits;
		this.minimumFieldAccessModifier = minimumFieldAccessModifier;
		this.minimumMethodAccessModifier = minimumMethodAccessModifier;
		this.considerAllClassesForClassCompletions = considerAllClassesForClassCompletions;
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

	public ExecutionLimits getExecutionLimits() {
		return executionLimits;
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
