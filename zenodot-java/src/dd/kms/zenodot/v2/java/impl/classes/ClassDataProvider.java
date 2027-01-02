package dd.kms.zenodot.v2.java.impl.classes;

import com.google.common.collect.*;
import com.google.common.primitives.Primitives;
import com.google.common.util.concurrent.Uninterruptibles;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.api.matching.MatchRating;
import dd.kms.zenodot.v2.java.api.matching.StringMatch;
import dd.kms.zenodot.v2.java.api.matching.TypeMatch;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.Imports;
import dd.kms.zenodot.v2.java.common.ClassInfo;
import dd.kms.zenodot.v2.java.common.multistringmatching.MultiStringMatcher;
import dd.kms.zenodot.v2.java.impl.matching.MatchRatings;
import dd.kms.zenodot.v2.java.impl.result.codecompletions.CodeCompletionFactory;
import dd.kms.zenodot.v2.java.impl.utils.ClassUtils;
import io.github.classgraph.ClassGraph;
import io.github.classgraph.ClassInfoList;
import io.github.classgraph.ScanResult;

import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Provides information about classes and packages: which classes and static members are imported, which packages
 * exist, and completions for class and package names. Ported from the old Zenodot.<br>
 * <br>
 * An instance belongs to one run: it starts with the imports of the settings, and the imports of the script are
 * added while the run evaluates them.
 */
public class ClassDataProvider
{
	private static final Map<String, Class<?>>	PRIMITIVE_CLASSES_BY_NAME	= Primitives.allPrimitiveTypes().stream()
		.collect(Collectors.toMap(Class::getName, clazz -> clazz));

	/**
	 * Classes that cannot be loaded are registered here and not suggested anymore
	 */
	private static final Set<ClassInfo>			CLASS_INFOS_WITH_ERRORS		= Collections.synchronizedSet(new HashSet<>());

	private static final String					SETTINGS_SOURCE				= "imported by the settings";

	private static volatile ClassIndex			CLASS_INDEX;

	private static ClassIndex getClassIndex() {
		ClassIndex classIndex = CLASS_INDEX;
		if (classIndex == null) {
			synchronized (ClassDataProvider.class) {
				classIndex = CLASS_INDEX;
				if (classIndex == null) {
					classIndex = CLASS_INDEX = new ClassIndex();
				}
			}
		}
		return classIndex;
	}

	/**
	 * Scans the class path. Calling this method is optional; it can save time when completions are
	 * requested for the first time.
	 */
	public static void preload() {
		getClassIndex();
	}

	public static void reportClassWithError(ClassInfo classInfo) {
		CLASS_INFOS_WITH_ERRORS.add(classInfo);
	}

	private static Set<ClassInfo> filterClassesWithoutErrors(Set<ClassInfo> classInfos) {
		return CLASS_INFOS_WITH_ERRORS.isEmpty()
			? classInfos
			: Sets.difference(classInfos, ImmutableSet.copyOf(CLASS_INFOS_WITH_ERRORS));
	}

	/**
	 * Single-type imports: the class of {@code this}, the classes imported by the settings and by the script, and
	 * member types imported by a single static import
	 */
	private final List<ImportedClass>		singleTypeImports		= new ArrayList<>();

	/**
	 * The classes in the package of {@code this} shadow classes imported on demand, as in Java
	 */
	@Nullable
	private final String					thisPackage;

	/**
	 * Packages and classes whose (member) types are imported on demand, including the implicit import of
	 * {@code java.lang}
	 */
	private final List<OnDemandImport>		onDemandImports			= new ArrayList<>();

	private final List<StaticImport>		singleStaticImports		= new ArrayList<>();
	private final List<StaticImport>		staticOnDemandImports	= new ArrayList<>();

	/**
	 * Returns the class with a qualified name or {@code null}, see {@link ClassUtils#getClassUnchecked}
	 */
	private final Function<String, Class<?>>	classLookup;

	public ClassDataProvider(Imports imports, @Nullable Class<?> thisClass, Function<String, Class<?>> classLookup) {
		this.classLookup = classLookup;
		String thisPackage = null;
		if (thisClass != null) {
			singleTypeImports.add(new ImportedClass(thisClass, "class of 'this'"));
			Package pack = thisClass.getPackage();
			// package is null for, e.g., arrays
			if (pack != null) {
				thisPackage = pack.getName();
			}
		}
		this.thisPackage = thisPackage;
		for (Class<?> importedClass : imports.getImportedClasses()) {
			singleTypeImports.add(new ImportedClass(importedClass, SETTINGS_SOURCE));
		}
		onDemandImports.add(new OnDemandImport("java.lang", null, false, "imported implicitly"));
		for (String packageName : imports.getImportedPackages()) {
			addOnDemandImport(packageName, SETTINGS_SOURCE);
		}
		for (Class<?> clazz : imports.getStaticMemberClasses()) {
			addStaticOnDemandImport(clazz, SETTINGS_SOURCE);
		}
	}

	public static boolean packageExists(String packageName) {
		return getClassIndex().packageNames.contains(packageName);
	}

	/**
	 * Returns the description of an import of the script for messages
	 */
	public static String getScriptSource(int position) {
		return "imported by the script at position " + position;
	}

	/*
	 * Imports of the script
	 */

	/**
	 * Adds a single-type import ({@code import a.b.C;} or {@code import static a.b.C.D;} for a member type).
	 * Returns the import it conflicts with, i.e., an import of another class with the same simple name, or
	 * {@code null}. A conflicting import is not added.
	 */
	@Nullable
	public ImportedClass addSingleTypeImport(Class<?> clazz, String source) {
		for (ImportedClass importedClass : singleTypeImports) {
			if (importedClass.getSimpleName().equals(clazz.getSimpleName())) {
				if (importedClass.getImportedClass() == clazz) {
					// importing the same class twice is allowed
					return null;
				}
				return importedClass;
			}
		}
		singleTypeImports.add(new ImportedClass(clazz, source));
		return null;
	}

	/**
	 * Adds the import of all classes of a package on demand ({@code import a.b.*;})
	 */
	public void addOnDemandImport(String packageName, String source) {
		onDemandImports.add(new OnDemandImport(packageName, null, false, source));
	}

	/**
	 * Adds the import of all member types of a class on demand ({@code import a.b.C.*;})
	 */
	public void addOnDemandImport(Class<?> clazz, String source) {
		onDemandImports.add(new OnDemandImport(null, clazz, false, source));
	}

	/**
	 * Adds the import of all static members of a class on demand ({@code import static a.b.C.*;})
	 */
	public void addStaticOnDemandImport(Class<?> clazz, String source) {
		staticOnDemandImports.add(new StaticImport(clazz, null, source));
		onDemandImports.add(new OnDemandImport(null, clazz, true, source));
	}

	/**
	 * Adds the import of the static fields and methods named {@code memberName} ({@code import static a.b.C.m;}).
	 * A member type of that name must be added with {@link #addSingleTypeImport(Class, String)}.
	 */
	public void addSingleStaticImport(Class<?> clazz, String memberName, String source) {
		singleStaticImports.add(new StaticImport(clazz, memberName, source));
	}

	/**
	 * Returns the single static imports of members named {@code memberName}
	 */
	public List<StaticImport> getSingleStaticImports(String memberName) {
		return singleStaticImports.stream()
			.filter(staticImport -> memberName.equals(staticImport.getMemberName()))
			.collect(Collectors.toList());
	}

	public List<StaticImport> getStaticOnDemandImports() {
		return Collections.unmodifiableList(staticOnDemandImports);
	}

	/**
	 * Returns the static imports of all members: the single static imports and the static imports on demand
	 */
	public List<StaticImport> getStaticImports() {
		List<StaticImport> staticImports = new ArrayList<>(singleStaticImports);
		staticImports.addAll(staticOnDemandImports);
		return staticImports;
	}

	/*
	 * Class lookup
	 */

	/**
	 * Returns the classes a simple name refers to, following Java's precedence: primitive types, single-type
	 * imports, classes in the package of {@code this}, imports on demand. The result contains one class, none, or,
	 * if the name is ambiguous, several classes of the same precedence.
	 */
	public List<ImportedClass> findImportedClasses(String simpleName) {
		Class<?> primitiveClass = PRIMITIVE_CLASSES_BY_NAME.get(simpleName);
		if (primitiveClass != null) {
			return Collections.singletonList(new ImportedClass(primitiveClass, "primitive type"));
		}
		Map<Class<?>, ImportedClass> singleTypeMatches = new LinkedHashMap<>();
		for (ImportedClass importedClass : singleTypeImports) {
			if (importedClass.getSimpleName().equals(simpleName)) {
				singleTypeMatches.putIfAbsent(importedClass.getImportedClass(), importedClass);
			}
		}
		if (!singleTypeMatches.isEmpty()) {
			return new ArrayList<>(singleTypeMatches.values());
		}
		if (thisPackage != null) {
			Class<?> clazz = getClassInPackage(thisPackage, simpleName);
			if (clazz != null) {
				return Collections.singletonList(new ImportedClass(clazz, "package of 'this'"));
			}
		}
		Map<Class<?>, ImportedClass> onDemandMatches = new LinkedHashMap<>();
		for (OnDemandImport onDemandImport : onDemandImports) {
			Class<?> clazz = findClass(onDemandImport, simpleName);
			if (clazz != null) {
				onDemandMatches.putIfAbsent(clazz, new ImportedClass(clazz, onDemandImport.source));
			}
		}
		return new ArrayList<>(onDemandMatches.values());
	}

	/**
	 * Returns a message for a simple name that refers to several classes
	 */
	public static String describeAmbiguity(String simpleName, List<ImportedClass> importedClasses) {
		return "Reference to '" + simpleName + "' is ambiguous: " + enumerate(importedClasses);
	}

	/**
	 * Returns a message for two single-type imports of different classes with the same simple name
	 */
	public static String describeConflict(ImportedClass existingImport, Class<?> newClass, String newSource) {
		return "Conflicting imports of '" + newClass.getSimpleName() + "': " + enumerate(Arrays.asList(existingImport, new ImportedClass(newClass, newSource)));
	}

	private static String enumerate(List<ImportedClass> importedClasses) {
		List<String> descriptions = importedClasses.stream().map(ImportedClass::toString).collect(Collectors.toList());
		int last = descriptions.size() - 1;
		return last == 0
			? descriptions.get(0)
			: String.join(", ", descriptions.subList(0, last)) + " and " + descriptions.get(last);
	}

	/**
	 * Returns the top level class {@code className} in package {@code packageName}, or {@code null}
	 */
	@Nullable
	public Class<?> getClassInPackage(String packageName, String className) {
		return classLookup.apply(packageName + "." + className);
	}

	@Nullable
	private Class<?> findClass(OnDemandImport onDemandImport, String simpleName) {
		if (onDemandImport.packageName != null) {
			return getClassInPackage(onDemandImport.packageName, simpleName);
		}
		Class<?> memberType = getMemberType(onDemandImport.memberTypeContainer, simpleName);
		return memberType != null && onDemandImport.accepts(memberType) ? memberType : null;
	}

	/**
	 * Returns the member type {@code name} of {@code clazz} (public or declared, also inherited public ones), or
	 * {@code null}
	 */
	@Nullable
	public static Class<?> getMemberType(@Nullable Class<?> clazz, String name) {
		if (clazz == null) {
			return null;
		}
		return getMemberTypes(clazz).stream()
			.filter(memberType -> memberType.getSimpleName().equals(name))
			.findFirst().orElse(null);
	}

	/**
	 * Returns the declared member types of {@code clazz} and the inherited public ones. A declared member type hides an
	 * inherited one with the same name.
	 */
	private static Collection<Class<?>> getMemberTypes(Class<?> clazz) {
		Map<String, Class<?>> memberTypes = new LinkedHashMap<>();
		Stream.of(clazz.getDeclaredClasses(), clazz.getClasses())
			.flatMap(Arrays::stream)
			.forEach(memberType -> memberTypes.putIfAbsent(memberType.getSimpleName(), memberType));
		addMemberTypesOfInterfaces(clazz, memberTypes);
		return memberTypes.values();
	}

	/**
	 * {@link Class#getClasses()} does not contain the member types of interfaces, e.g. {@code Map.Entry} for {@code HashMap}
	 */
	private static void addMemberTypesOfInterfaces(Class<?> clazz, Map<String, Class<?>> memberTypes) {
		for (Class<?> c = clazz; c != null; c = c.getSuperclass()) {
			for (Class<?> superInterface : c.getInterfaces()) {
				for (Class<?> memberType : superInterface.getDeclaredClasses()) {
					memberTypes.putIfAbsent(memberType.getSimpleName(), memberType);
				}
				addMemberTypesOfInterfaces(superInterface, memberTypes);
			}
		}
	}

	private Set<Class<?>> getImportedClassesForCompletion() {
		Set<Class<?>> importedClasses = new LinkedHashSet<>(Primitives.allPrimitiveTypes());
		singleTypeImports.forEach(importedClass -> importedClasses.add(importedClass.getImportedClass()));
		for (OnDemandImport onDemandImport : onDemandImports) {
			if (onDemandImport.memberTypeContainer != null) {
				for (Class<?> memberType : getMemberTypes(onDemandImport.memberTypeContainer)) {
					if (onDemandImport.accepts(memberType)) {
						importedClasses.add(memberType);
					}
				}
			}
		}
		return importedClasses;
	}

	private Set<String> getImportedPackagesForCompletion() {
		Set<String> importedPackages = new LinkedHashSet<>();
		if (thisPackage != null) {
			importedPackages.add(thisPackage);
		}
		for (OnDemandImport onDemandImport : onDemandImports) {
			if (onDemandImport.packageName != null) {
				importedPackages.add(onDemandImport.packageName);
			}
		}
		return importedPackages;
	}

	private static Set<ClassInfo> getTopLevelClassesInPackages(Collection<String> packageNames) {
		ClassIndex classIndex = getClassIndex();
		Set<ClassInfo> classes = new HashSet<>();
		for (String packageName : Iterables.filter(packageNames, Objects::nonNull)) {
			classes.addAll(classIndex.topLevelClassInfosByPackageNames.get(packageName));
		}
		return filterClassesWithoutErrors(classes);
	}

	/*
	 * Package Completions
	 */
	public static List<CodeCompletion> completePackage(int insertionBegin, int insertionEnd, String packagePrefix) {
		String parentPackage = ClassUtils.getParentPath(packagePrefix);
		int lastSeparatorIndex = ClassUtils.lastIndexOfPathSeparator(packagePrefix);
		List<String> suggestedPackageNames = new ArrayList<>();
		for (String packageName : getClassIndex().packageNames) {
			if (ClassUtils.lastIndexOfPathSeparator(packageName) != lastSeparatorIndex) {
				continue;
			}
			if (parentPackage != null && !packageName.startsWith(parentPackage)) {
				continue;
			}
			suggestedPackageNames.add(packageName);
		}
		String subpackagePrefix = ClassUtils.getLeafOfPath(packagePrefix);
		return suggestedPackageNames.stream()
			.map(packageName -> CodeCompletionFactory.packageCompletion(packageName, insertionBegin, insertionEnd, ratePackage(packageName, subpackagePrefix)))
			.collect(Collectors.toList());
	}

	private static MatchRating ratePackage(String packageName, String expectedName) {
		int lastDotIndex = packageName.lastIndexOf('.');
		String subpackageName = packageName.substring(lastDotIndex + 1);
		StringMatch stringMatch = MatchRatings.rateStringMatch(expectedName, subpackageName);
		return MatchRatings.create(stringMatch, TypeMatch.NONE, false);
	}

	/*
	 * Class Completions
	 */
	public static List<CodeCompletion> completeClassesInPackage(int insertionBegin, int insertionEnd, String packageName, String classPrefix) {
		Set<ClassInfo> suggestedClasses = filterClassesWithoutErrors(getClassIndex().topLevelClassInfosByPackageNames.get(packageName));
		return suggestedClasses.stream()
			.map(classInfo -> CodeCompletionFactory.classCompletion(classInfo, insertionBegin, insertionEnd, false, rateClass(classInfo, classPrefix)))
			.collect(Collectors.toList());
	}

	public List<CodeCompletion> completeClassName(int insertionBegin, int insertionEnd, String classPrefix, boolean considerAllClasses) {
		ImmutableList.Builder<CodeCompletion> completionsBuilder = ImmutableList.builder();

		Set<ClassInfo> importedClasses = getImportedClassesForCompletion().stream().map(clazz -> new ClassInfo(clazz.getName())).collect(Collectors.toSet());
		Set<ClassInfo> topLevelClassesInPackages = getTopLevelClassesInPackages(getImportedPackagesForCompletion());
		Set<ClassInfo> additionalTopLevelClassesInPackage = Sets.difference(topLevelClassesInPackages, importedClasses);

		completionsBuilder.addAll(completeUnqualifiedClass(insertionBegin, insertionEnd, classPrefix, importedClasses));
		completionsBuilder.addAll(completeUnqualifiedClass(insertionBegin, insertionEnd, classPrefix, additionalTopLevelClassesInPackage));

		if (!classPrefix.isEmpty() && considerAllClasses) {
			// We only search all top level classes if the class prefix is not empty to avoid generating code completions for all top level classes
			Set<ClassInfo> classesToIgnoreForQualifiedClasses = Sets.union(importedClasses, additionalTopLevelClassesInPackage);
			completionsBuilder.addAll(completeUnqualifiedClassNameToQualifiedClass(insertionBegin, insertionEnd, classPrefix, classesToIgnoreForQualifiedClasses));
		}
		return completionsBuilder.build();
	}

	private static List<CodeCompletion> completeUnqualifiedClass(int insertionBegin, int insertionEnd, String classPrefix, Set<ClassInfo> classes) {
		if (ClassUtils.lastIndexOfPathSeparator(classPrefix) >= 0) {
			// class is fully qualified, so no match
			return ImmutableList.of();
		}
		return filterClassesWithoutErrors(classes).stream()
			.map(classInfo -> CodeCompletionFactory.classCompletion(classInfo, insertionBegin, insertionEnd, false, rateClass(classInfo, classPrefix)))
			.collect(Collectors.toList());
	}

	private static List<CodeCompletion> completeUnqualifiedClassNameToQualifiedClass(int insertionBegin, int insertionEnd, String classPrefix, Set<ClassInfo> classesToIgnore) {
		ImmutableList.Builder<CodeCompletion> completionsBuilder = ImmutableList.builder();
		Set<ClassInfo> classInfos = filterClassesWithoutErrors(getClassIndex().classesByUnqualifiedNames.search(classPrefix, 100));
		for (ClassInfo classInfo : Sets.difference(classInfos, classesToIgnore)) {
			StringMatch stringMatch = MatchRatings.rateStringMatch(classPrefix, classInfo.getUnqualifiedName());
			if (stringMatch != StringMatch.NONE) {
				MatchRating rating = MatchRatings.create(stringMatch, TypeMatch.NONE, false);
				completionsBuilder.add(CodeCompletionFactory.classCompletion(classInfo, insertionBegin, insertionEnd, true, rating));
			}
		}
		return completionsBuilder.build();
	}

	public static List<CodeCompletion> completeInnerClass(String expectedName, Class<?> contextClass, int insertionBegin, int insertionEnd) {
		Set<ClassInfo> classesToConsider = filterClassesWithoutErrors(
			getMemberTypes(contextClass).stream()
				.map(clazz -> new ClassInfo(clazz.getName()))
				.collect(Collectors.toSet())
		);
		return classesToConsider.stream()
			.map(classInfo -> CodeCompletionFactory.classCompletion(classInfo, insertionBegin, insertionEnd, false, rateClass(classInfo, expectedName)))
			.collect(Collectors.toList());
	}

	private static MatchRating rateClass(ClassInfo classInfo, String simpleClassName) {
		StringMatch stringMatch = MatchRatings.rateStringMatch(simpleClassName, classInfo.getUnqualifiedName());
		return MatchRatings.create(stringMatch, TypeMatch.NONE, false);
	}

	/**
	 * An import on demand of the classes of a package or of the member types of a class
	 */
	private static final class OnDemandImport
	{
		@Nullable
		final String	packageName;
		@Nullable
		final Class<?>	memberTypeContainer;
		final boolean	staticMemberTypesOnly;
		final String	source;

		OnDemandImport(@Nullable String packageName, @Nullable Class<?> memberTypeContainer, boolean staticMemberTypesOnly, String source) {
			this.packageName = packageName;
			this.memberTypeContainer = memberTypeContainer;
			this.staticMemberTypesOnly = staticMemberTypesOnly;
			this.source = source;
		}

		/**
		 * A static import only imports static member types. Member interfaces and enums are implicitly static.
		 */
		boolean accepts(Class<?> memberType) {
			return !staticMemberTypesOnly || Modifier.isStatic(memberType.getModifiers());
		}
	}

	private static class ClassIndex
	{
		private final SetMultimap<String, ClassInfo>	topLevelClassInfosByPackageNames	= HashMultimap.create();
		private final Set<String>						packageNames;
		private final MultiStringMatcher<ClassInfo>		classesByUnqualifiedNames			= new MultiStringMatcher<>();

		ClassIndex() {
			int parallelism = Math.max(1, Runtime.getRuntime().availableProcessors() / 2);
			ExecutorService executorService = Executors.newFixedThreadPool(parallelism);
			Future<ScanResult> scan = new ClassGraph()
				.enableSystemJarsAndModules()
				.enableClassInfo()
				.ignoreClassVisibility()
				.removeTemporaryFilesAfterScan()
				.scanAsync(executorService, parallelism);
			// all later runs need the index, so a run that is aborted by an interrupt still completes it and ends at its next step
			try (ScanResult scanResult = Uninterruptibles.getUninterruptibly(scan)) {
				ClassInfoList allClasses = scanResult.getAllClasses();
				for (io.github.classgraph.ClassInfo clazz : allClasses) {
					String qualifiedClassName = clazz.getName();
					ClassInfo classInfo = new ClassInfo(qualifiedClassName);
					if (!clazz.isInnerClass()) {
						String packageName = ClassUtils.getParentPath(classInfo.getNormalizedName());
						topLevelClassInfosByPackageNames.put(packageName, classInfo);
					}
					String unqualifiedName = ClassUtils.getLeafOfPath(qualifiedClassName);
					classesByUnqualifiedNames.put(unqualifiedName, classInfo);
				}
			} catch (ExecutionException e) {
				throw new IllegalStateException("Cannot scan the class path: " + e.getCause(), e.getCause());
			} finally {
				executorService.shutdown();
			}

			Set<String> packageNames = new LinkedHashSet<>();
			for (String mainPackageName : topLevelClassInfosByPackageNames.keySet()) {
				for (String packageName = mainPackageName; packageName != null; packageName = ClassUtils.getParentPath(packageName)) {
					packageNames.add(packageName);
				}
			}
			this.packageNames = ImmutableSet.copyOf(packageNames);
		}
	}
}
