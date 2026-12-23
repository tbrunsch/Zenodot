package dd.kms.zenodot.v2.java.api.settings;

import dd.kms.zenodot.v2.core.access.AccessListener;
import dd.kms.zenodot.v2.core.eval.ExecutionLimits;
import dd.kms.zenodot.v2.java.api.ZenodotExtension;
import dd.kms.zenodot.v2.java.common.AccessModifier;
import dd.kms.zenodot.v2.java.impl.utils.ClassUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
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
		builder.staticMemberClasses.addAll(settings.getImports().getStaticMemberClasses());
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
	private final Set<Class<?>>			staticMemberClasses						= new LinkedHashSet<>();
	private Optional<Duration>			timeout									= Optional.empty();
	private OptionalLong				stepLimit								= OptionalLong.empty();
	private AccessModifier				minimumFieldAccessModifier				= AccessModifier.PUBLIC;
	private AccessModifier				minimumMethodAccessModifier				= AccessModifier.PUBLIC;
	private boolean						considerAllClassesForClassCompletions	= false;
	private final List<ZenodotExtension>	extensions							= new ArrayList<>();

	private ParserSettingsBuilder() {}

	/**
	 * Sets how types are determined in expressions. Code always has static typing.
	 */
	public ParserSettingsBuilder evaluationMode(EvaluationMode evaluationMode) {
		this.evaluationMode = evaluationMode;
		return this;
	}

	public ParserSettingsBuilder completionMode(CompletionMode completionMode) {
		this.completionMode = completionMode;
		return this;
	}

	public ParserSettingsBuilder importClasses(Class<?>... classes) {
		return importClasses(Arrays.asList(classes));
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
			importedClasses.add(ClassUtils.loadClass(ClassUtils.normalizeClassName(className)));
		}
		return this;
	}

	public ParserSettingsBuilder importPackages(String... packageNames) {
		return importPackages(Arrays.asList(packageNames));
	}

	public ParserSettingsBuilder importPackages(Iterable<String> packageNames) {
		packageNames.forEach(importedPackages::add);
		return this;
	}

	/**
	 * Imports the static members (fields, methods and member types) of the classes on demand, like
	 * {@code import static a.b.C.*;} in a script
	 */
	public ParserSettingsBuilder importStaticMembers(Class<?>... classes) {
		return importStaticMembers(Arrays.asList(classes));
	}

	/**
	 * See {@link #importStaticMembers(Class[])}
	 */
	public ParserSettingsBuilder importStaticMembers(Iterable<Class<?>> classes) {
		classes.forEach(staticMemberClasses::add);
		return this;
	}

	/**
	 * Sets the time a run may take. See {@link ExecutionLimits} for what is limited and what is not.<br>
	 * <br>
	 * The limits apply to every run of the interpreter and to every call of a script lambda after the run that
	 * created it. A call of a parser method (e.g. {@code execute}, {@code getCompletions}) usually consists of one
	 * run; {@code evaluate} and {@code execute} run an analysis before the execution, except for expressions
	 * under {@link EvaluationMode#DYNAMIC_TYPING}. Each run gets the full limits. The analysis evaluates each node about
	 * once, so it takes few steps compared to the execution. When a limit is reached, the run is aborted with an
	 * {@link dd.kms.zenodot.v2.java.api.ExecutionAbortedException} (or an
	 * {@link dd.kms.zenodot.v2.core.eval.ExecutionAbortedError} from a lambda called later).
	 */
	public ParserSettingsBuilder timeout(Duration timeout) {
		this.timeout = Optional.of(timeout);
		return this;
	}

	/**
	 * Sets the number of steps (evaluated nodes) a run may take. See {@link ExecutionLimits} and
	 * {@link #timeout(Duration)}.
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

	/**
	 * Adds a listener that is called before every access of a script to a construct, tagged or not, and can deny it.
	 * See {@link AccessListener}.
	 */
	public ParserSettingsBuilder accessListener(AccessListener listener) {
		return extension((grammar, resolver) -> resolver.accessListener(listener));
	}

	/**
	 * Assigns tags to a construct: a {@link dd.kms.zenodot.v2.java.api.tags.PackageRef}, a class, a field, a method, a
	 * constructor or a node class. A tag on a method also applies to the methods that override it.
	 */
	public ParserSettingsBuilder tag(Object construct, String... tags) {
		return extension((grammar, resolver) -> resolver.tag(construct, tags));
	}

	/**
	 * Declares that {@code tag} belongs to {@code parentTag}
	 */
	public ParserSettingsBuilder tagRelation(String tag, String parentTag) {
		return extension((grammar, resolver) -> resolver.tagRelation(tag, parentTag));
	}

	public ParserSettings build() {
		Imports imports = new Imports(importedClasses, importedPackages, staticMemberClasses);
		ExecutionLimits executionLimits = new ExecutionLimits(timeout, stepLimit);
		return new ParserSettings(evaluationMode, completionMode, imports, executionLimits, minimumFieldAccessModifier, minimumMethodAccessModifier, considerAllClassesForClassCompletions, extensions);
	}
}
