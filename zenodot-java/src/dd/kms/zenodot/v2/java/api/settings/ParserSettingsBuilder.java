package dd.kms.zenodot.v2.java.api.settings;

import dd.kms.zenodot.v2.java.api.ZenodotExtension;
import dd.kms.zenodot.v2.java.common.AccessModifier;
import dd.kms.zenodot.v2.java.impl.utils.ClassUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

/**
 * Builder for {@link ParserSettings}. Defaults: {@link EvaluationMode#MIXED},
 * {@link CompletionMode#COMPLETE_AND_REPLACE_WHOLE_WORDS}, only public fields and methods, no imports, no
 * execution limits.
 */
public final class ParserSettingsBuilder
{
	public static ParserSettingsBuilder create() {
		return new ParserSettingsBuilder();
	}

	public static ParserSettingsBuilder create(ParserSettings settings) {
		ParserSettingsBuilder builder = new ParserSettingsBuilder();
		builder.evaluationMode = settings.getEvaluationMode();
		builder.completionMode = settings.getCompletionMode();
		builder.importedClasses.addAll(settings.getImports().getImportedClasses());
		builder.importedPackages.addAll(settings.getImports().getImportedPackages());
		builder.timeout = settings.getExecutionLimits().getTimeout();
		builder.stepLimit = settings.getExecutionLimits().getStepLimit();
		builder.minimumFieldAccessModifier = settings.getMinimumFieldAccessModifier();
		builder.minimumMethodAccessModifier = settings.getMinimumMethodAccessModifier();
		builder.considerAllClassesForClassCompletions = settings.isConsiderAllClassesForClassCompletions();
		builder.extensions.addAll(settings.getExtensions());
		return builder;
	}

	private EvaluationMode				evaluationMode							= EvaluationMode.MIXED;
	private CompletionMode				completionMode							= CompletionMode.COMPLETE_AND_REPLACE_WHOLE_WORDS;
	private final Set<Class<?>>			importedClasses							= new LinkedHashSet<>();
	private final Set<String>			importedPackages						= new LinkedHashSet<>();
	private Optional<Duration>			timeout									= Optional.empty();
	private OptionalLong				stepLimit								= OptionalLong.empty();
	private AccessModifier				minimumFieldAccessModifier				= AccessModifier.PUBLIC;
	private AccessModifier				minimumMethodAccessModifier				= AccessModifier.PUBLIC;
	private boolean						considerAllClassesForClassCompletions	= false;
	private final List<ZenodotExtension>	extensions							= new ArrayList<>();

	private ParserSettingsBuilder() {}

	public ParserSettingsBuilder evaluationMode(EvaluationMode evaluationMode) {
		this.evaluationMode = evaluationMode;
		return this;
	}

	public ParserSettingsBuilder completionMode(CompletionMode completionMode) {
		this.completionMode = completionMode;
		return this;
	}

	public ParserSettingsBuilder importClasses(Iterable<Class<?>> classes) {
		classes.forEach(importedClasses::add);
		return this;
	}

	/**
	 * Imports classes by their names. Inner classes can be separated by '.' or '$'.
	 */
	public ParserSettingsBuilder importClassesByName(Iterable<String> classNames) throws ClassNotFoundException {
		for (String className : classNames) {
			importedClasses.add(Class.forName(ClassUtils.normalizeClassName(className)));
		}
		return this;
	}

	public ParserSettingsBuilder importPackages(Iterable<String> packageNames) {
		packageNames.forEach(importedPackages::add);
		return this;
	}

	/**
	 * Sets the time a run may take. See {@link ExecutionLimits} for what is limited and what is not.
	 */
	public ParserSettingsBuilder timeout(Duration timeout) {
		this.timeout = Optional.of(timeout);
		return this;
	}

	/**
	 * Sets the number of steps (evaluated nodes) a run may take. See {@link ExecutionLimits}.
	 */
	public ParserSettingsBuilder stepLimit(long stepLimit) {
		this.stepLimit = OptionalLong.of(stepLimit);
		return this;
	}

	public ParserSettingsBuilder minimumFieldAccessModifier(AccessModifier minimumAccessModifier) {
		this.minimumFieldAccessModifier = minimumAccessModifier;
		return this;
	}

	public ParserSettingsBuilder minimumMethodAccessModifier(AccessModifier minimumAccessModifier) {
		this.minimumMethodAccessModifier = minimumAccessModifier;
		return this;
	}

	public ParserSettingsBuilder considerAllClassesForClassCompletions(boolean considerAllClassesForClassCompletions) {
		this.considerAllClassesForClassCompletions = considerAllClassesForClassCompletions;
		return this;
	}

	/**
	 * Adds an extension. Extensions are applied in the order they are added.
	 */
	public ParserSettingsBuilder extension(ZenodotExtension extension) {
		extensions.add(extension);
		return this;
	}

	public ParserSettings build() {
		Imports imports = new Imports(importedClasses, importedPackages);
		ExecutionLimits executionLimits = new ExecutionLimits(timeout, stepLimit);
		return new ParserSettings(evaluationMode, completionMode, imports, executionLimits, minimumFieldAccessModifier, minimumMethodAccessModifier, considerAllClassesForClassCompletions, extensions);
	}
}
