package dd.kms.zenodot.v2.java.api.settings;

import dd.kms.zenodot.v2.core.access.AccessListener;
import dd.kms.zenodot.v2.core.eval.ExecutionLimits;
import dd.kms.zenodot.v2.java.api.ZenodotExtension;
import dd.kms.zenodot.v2.java.api.tags.PackageRef;
import dd.kms.zenodot.v2.java.common.AccessModifier;
import dd.kms.zenodot.v2.java.impl.utils.ClassUtils;

import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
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
		this.evaluationMode = Objects.requireNonNull(evaluationMode);
		return this;
	}

	public ParserSettingsBuilder completionMode(CompletionMode completionMode) {
		this.completionMode = Objects.requireNonNull(completionMode);
		return this;
	}

	public ParserSettingsBuilder importClasses(Class<?>... classes) {
		return importClasses(Arrays.asList(classes));
	}

	public ParserSettingsBuilder importClasses(Iterable<Class<?>> classes) {
		for (Class<?> clazz : classes) {
			if (clazz.isPrimitive() || clazz.isArray()) {
				throw new IllegalArgumentException("'" + clazz.getName() + "' cannot be imported");
			}
			importedClasses.add(clazz);
		}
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

	/**
	 * Imports all classes of the packages on demand. Pass names without {@code .*}. As the class path is only searched when it
	 * is needed, a package that does not exist is no error.
	 */
	public ParserSettingsBuilder importPackages(Iterable<String> packageNames) {
		for (String packageName : packageNames) {
			if (!packageName.matches("[^\\s.*;]+(\\.[^\\s.*;]+)*")) {
				throw new IllegalArgumentException("'" + packageName + "' is no name of a package");
			}
			importedPackages.add(packageName);
		}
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
		classes.forEach(clazz -> staticMemberClasses.add(Objects.requireNonNull(clazz)));
		return this;
	}

	/**
	 * Sets the time a run may take. See {@link ExecutionLimits} for what is limited and what is not.<br>
	 * <br>
	 * The limits apply to every run of the interpreter and to every call of a script lambda after the run that
	 * created it. A call of a parser method (e.g. {@code getCompletions}) usually consists of one
	 * run; {@code evaluate} runs an analysis before the execution, except for expressions
	 * under {@link EvaluationMode#DYNAMIC_TYPING}. Each run gets the full limits. The analysis evaluates each node about
	 * once, so it takes few steps compared to the execution. When a limit is reached, the run is aborted with an
	 * {@link dd.kms.zenodot.v2.java.api.ExecutionAbortedException} (or an
	 * {@link dd.kms.zenodot.v2.core.eval.ExecutionAbortedError} from a lambda called later).
	 */
	public ParserSettingsBuilder timeout(Duration timeout) {
		new ExecutionLimits(Optional.of(timeout), OptionalLong.empty());	// checks the value
		this.timeout = Optional.of(timeout);
		return this;
	}

	/**
	 * Sets the number of steps (evaluated nodes) a run may take. See {@link ExecutionLimits} and
	 * {@link #timeout(Duration)}.
	 */
	public ParserSettingsBuilder stepLimit(long stepLimit) {
		new ExecutionLimits(Optional.empty(), OptionalLong.of(stepLimit));	// checks the value
		this.stepLimit = OptionalLong.of(stepLimit);
		return this;
	}

	public ParserSettingsBuilder minimumFieldAccessModifier(AccessModifier minimumAccessModifier) {
		this.minimumFieldAccessModifier = Objects.requireNonNull(minimumAccessModifier);
		return this;
	}

	public ParserSettingsBuilder minimumMethodAccessModifier(AccessModifier minimumAccessModifier) {
		this.minimumMethodAccessModifier = Objects.requireNonNull(minimumAccessModifier);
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
		extensions.add(Objects.requireNonNull(extension));
		return this;
	}

	/**
	 * Adds a listener that is called before every access of a script to a construct, tagged or not, and can deny it.
	 * See {@link AccessListener}.
	 */
	public ParserSettingsBuilder accessListener(AccessListener listener) {
		Objects.requireNonNull(listener);
		return extension((grammar, resolver) -> resolver.accessListener(listener));
	}

	/**
	 * Assigns tags to a construct: a {@link dd.kms.zenodot.v2.java.api.tags.PackageRef}, a class, a field, a method, a
	 * constructor or a node class. A tag on a method also applies to the methods that override it.
	 *
	 * @throws IllegalArgumentException if the construct is something else, e.g. the name of a class, or if there is no tag
	 */
	public ParserSettingsBuilder tag(Object construct, String... tags) {
		if (!(construct instanceof PackageRef || construct instanceof Class || construct instanceof Field || construct instanceof Executable)) {
			throw new IllegalArgumentException("Cannot tag '" + construct + "': expected a PackageRef, Class, Field, Method or Constructor");
		}
		if (tags.length == 0) {
			throw new IllegalArgumentException("No tag for " + construct);
		}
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
