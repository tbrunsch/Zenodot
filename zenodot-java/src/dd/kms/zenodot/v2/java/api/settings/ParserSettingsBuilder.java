package dd.kms.zenodot.v2.java.api.settings;

import dd.kms.zenodot.v2.core.access.AccessListener;
import dd.kms.zenodot.v2.core.access.AccessTargetProvider;
import dd.kms.zenodot.v2.core.eval.RunGuard;
import dd.kms.zenodot.v2.java.api.ZenodotExtension;
import dd.kms.zenodot.v2.java.api.tags.ClassMembers;
import dd.kms.zenodot.v2.java.api.tags.JavaConstructs;
import dd.kms.zenodot.v2.java.api.tags.PackagePattern;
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
import java.util.Set;

/**
 * Builder for {@link ParserSettings}. Defaults: {@link EvaluationMode#MIXED},
 * {@link CompletionMode#COMPLETE_AND_REPLACE_WHOLE_WORDS}, only public fields and methods, no imports, no
 * timeout.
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
		builder.timeout = settings.getTimeout();
		builder.minimumFieldAccessModifier = settings.getMinimumFieldAccessModifier();
		builder.minimumMethodAccessModifier = settings.getMinimumMethodAccessModifier();
		builder.considerAllClassesForClassCompletions = settings.isConsiderAllClassesForClassCompletions();
		builder.reportUnknownPackages = settings.isReportUnknownPackages();
		builder.extensions.addAll(settings.getExtensions());
		return builder;
	}

	private EvaluationMode				evaluationMode							= EvaluationMode.MIXED;
	private CompletionMode				completionMode							= CompletionMode.COMPLETE_AND_REPLACE_WHOLE_WORDS;
	private final Set<Class<?>>			importedClasses							= new LinkedHashSet<>();
	private final Set<String>			importedPackages						= new LinkedHashSet<>();
	private final Set<Class<?>>			staticMemberClasses						= new LinkedHashSet<>();
	private Optional<Duration>			timeout									= Optional.empty();
	private AccessModifier				minimumFieldAccessModifier				= AccessModifier.PUBLIC;
	private AccessModifier				minimumMethodAccessModifier				= AccessModifier.PUBLIC;
	private boolean						considerAllClassesForClassCompletions	= false;
	private boolean						reportUnknownPackages					= true;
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
	 * Sets the time a run may take. See {@link RunGuard} for what a timeout can stop and what not.<br>
	 * <br>
	 * The timeout applies to every run of the interpreter. A call of a parser method (e.g. {@code getCompletions}) usually consists of one
	 * run; {@code evaluate} runs an analysis before the execution, except for expressions
	 * under {@link EvaluationMode#DYNAMIC_TYPING}. Each run gets the full time. The analysis evaluates each node about
	 * once, so it is usually short compared to the execution. The parser also gets the full time, although it usually only needs
	 * milliseconds. The first run that needs the class index also builds it, unless
	 * {@link dd.kms.zenodot.v2.java.api.Parsers#preloadClasses()} has been called before.
	 * When the timeout is exceeded, the run or the parser is aborted with an {@link dd.kms.zenodot.v2.java.api.ExecutionAbortedException}.<br>
	 * <br>
	 * The timeout does not apply to what a text returns, e.g. to calls of a lambda after the run that created it. This includes the
	 * lambdas of a {@link dd.kms.zenodot.v2.java.api.LambdaExpressionParser}. To limit them, wrap the calls in
	 * {@link RunGuard#run}.
	 *
	 * @throws IllegalArgumentException if {@code timeout} is not positive
	 */
	public ParserSettingsBuilder timeout(Duration timeout) {
		this.timeout = Optional.of(RunGuard.checkIsValid(timeout));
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
	 * constructor, a node class or {@link ClassMembers}. A tag on a method also applies to the methods that override it. If the
	 * listener should react to all calls that end in a certain method, tag the method itself: a call through a super type has the tags
	 * of the method that is executed as well.
	 *
	 * @throws IllegalArgumentException if the construct is something else, e.g. the name of a class, or if there is no tag
	 */
	public ParserSettingsBuilder tag(Object construct, String... tags) {
		if (!(construct instanceof PackageRef || construct instanceof ClassMembers || construct instanceof Class || construct instanceof Field || construct instanceof Executable)) {
			throw new IllegalArgumentException("Cannot tag '" + construct + "': expected a PackageRef, ClassMembers, Class, Field, Method or Constructor");
		}
		if (tags.length == 0) {
			throw new IllegalArgumentException("No tag for " + construct);
		}
		return extension((grammar, resolver) -> resolver.tag(construct, tags));
	}

	/**
	 * Declares that {@code tag} belongs to {@code parentTag}. A tag may belong to several tags, but circular relations are
	 * not allowed: creating a parser with these settings throws an {@link IllegalArgumentException}.
	 */
	public ParserSettingsBuilder tagRelation(String tag, String parentTag) {
		return extension((grammar, resolver) -> resolver.tagRelation(tag, parentTag));
	}

	/**
	 * Describes a tag for developers and log files, e.g. "Changes channels". The description is part of each
	 * {@link dd.kms.zenodot.v2.core.access.TagAssignment}.
	 */
	public ParserSettingsBuilder tagDescription(String tag, String description) {
		return extension((grammar, resolver) -> resolver.tagDescription(tag, description));
	}

	/**
	 * Declares that somebody has looked at a package, i.e. that its critical members have tags. This does not mean that they are allowed. All accesses to
	 * other packages get the tag {@link JavaConstructs#UNKNOWN_PACKAGE_TAG "unknown package"}, also if no package has been declared at all. Zenodot does not
	 * deny them; a listener can ask the user, for example.<br>
	 * <br>
	 * A method is known if it, or a method it overrides, is declared in a known package. So {@code list.size()} is known if {@code java.util} is known, no matter
	 * which class implements the list. When an object is created, only the access to its class gets the tag, but not the one to the constructor. Classes without a
	 * package are never known.<br>
	 * <br>
	 * The tag files of the module {@code tag-files-v2} declare the packages of Java and Zenodot. The declarations of all files, extensions and calls of this
	 * method are combined.
	 *
	 * @param packagePattern	{@code com.example} for one package, {@code com.example.**} for a package with all its subpackages. It is not checked whether the
	 *							package exists.
	 * @throws IllegalArgumentException if the text has another form
	 */
	public ParserSettingsBuilder knownPackage(String packagePattern) {
		PackagePattern.parse(packagePattern);
		return extension((grammar, resolver) -> resolver.knownPackage(packagePattern));
	}

	/**
	 * If false, no access gets the tag "unknown package" (see {@link #knownPackage(String)}). The default is true. Extensions cannot change this setting.
	 */
	public ParserSettingsBuilder reportUnknownPackages(boolean reportUnknownPackages) {
		this.reportUnknownPackages = reportUnknownPackages;
		return this;
	}

	/**
	 * Registers what calls of a method or constructor, or accesses to another construct, cause depending on their arguments:
	 * <pre>
	 * accessTargets(App.class.getMethod("create", Class.class), call -&gt; Collections.singletonList(AccessTarget.call(call.getArgument(0))))
	 * </pre>
	 * With it, {@code app.create(Label.class)} is also an access to {@code Label} with the tags of that class. Like a tag, the provider also applies to
	 * overriding methods, and {@code construct} can be {@link dd.kms.zenodot.v2.java.api.tags.ClassMembers}. In a report, only class literals and constant
	 * expressions are known. For other values, the target is a {@link dd.kms.zenodot.v2.core.access.UnknownTarget}.
	 */
	public ParserSettingsBuilder accessTargets(Object construct, AccessTargetProvider provider) {
		return extension((grammar, resolver) -> resolver.accessTargets(construct, provider));
	}

	public ParserSettings build() {
		Imports imports = new Imports(importedClasses, importedPackages, staticMemberClasses);
		return new ParserSettings(evaluationMode, completionMode, imports, timeout, minimumFieldAccessModifier, minimumMethodAccessModifier, considerAllClassesForClassCompletions, reportUnknownPackages, extensions);
	}
}
