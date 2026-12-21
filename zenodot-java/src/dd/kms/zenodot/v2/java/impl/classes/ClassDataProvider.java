package dd.kms.zenodot.v2.java.impl.classes;

import com.google.common.collect.*;
import com.google.common.primitives.Primitives;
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

import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Provides information about classes and packages: which classes are imported, which packages exist, and
 * completions for class and package names. Ported from the old Zenodot.
 */
public class ClassDataProvider
{
	private static final Map<String, Class<?>>	PRIMITIVE_CLASSES_BY_NAME	= Primitives.allPrimitiveTypes().stream()
		.collect(Collectors.toMap(Class::getName, clazz -> clazz));

	/**
	 * Classes that cannot be loaded are registered here and not suggested anymore
	 */
	private static final Set<ClassInfo>			CLASS_INFOS_WITH_ERRORS		= Collections.synchronizedSet(new HashSet<>());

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

	private final Imports		imports;
	@Nullable
	private final Class<?>		thisClass;

	public ClassDataProvider(Imports imports, @Nullable Class<?> thisClass) {
		this.imports = imports;
		this.thisClass = thisClass;
	}

	public static boolean packageExists(String packageName) {
		return getClassIndex().packageNames.contains(packageName);
	}

	/**
	 * Returns the class with the given simple name (or a name of the form {@code Outer.Inner}) if it is
	 * imported, is in an imported package, is in {@code java.lang} or is a primitive type
	 */
	@Nullable
	public Class<?> getImportedClass(String className) {
		return Stream.<Function<String, Class<?>>>of(
				PRIMITIVE_CLASSES_BY_NAME::get,
				this::getClassImportedViaClassName,
				this::getClassImportedViaPackage
			).map(f -> f.apply(className))
			.filter(Objects::nonNull)
			.findFirst().orElse(null);
	}

	@Nullable
	private Class<?> getClassImportedViaClassName(String className) {
		for (Class<?> importedClass : getImportedClasses()) {
			String unqualifiedName = importedClass.getSimpleName();
			if (className.equals(unqualifiedName) || className.startsWith(unqualifiedName + ".")) {
				String fullyQualifiedClassName = importedClass.getName()
					+ className.substring(unqualifiedName.length()).replace('.', '$');
				return ClassUtils.getClassUnchecked(fullyQualifiedClassName);
			}
		}
		return null;
	}

	@Nullable
	private Class<?> getClassImportedViaPackage(String className) {
		return getImportedPackages().stream()
			.map(packageName -> packageName + "." + className)
			.map(ClassUtils::getClassUnchecked)
			.filter(Objects::nonNull)
			.findFirst().orElse(null);
	}

	/**
	 * Returns the top level class {@code className} in package {@code packageName}, or {@code null}
	 */
	@Nullable
	public static Class<?> getClassInPackage(String packageName, String className) {
		return ClassUtils.getClassUnchecked(packageName + "." + className);
	}

	private Set<Class<?>> getImportedClasses() {
		Set<Class<?>> importedClasses = new LinkedHashSet<>(Primitives.allPrimitiveTypes());
		if (thisClass != null) {
			importedClasses.add(thisClass);
		}
		importedClasses.addAll(imports.getImportedClasses());
		return importedClasses;
	}

	private Set<String> getImportedPackages() {
		Set<String> importedPackages = new LinkedHashSet<>();
		if (thisClass != null) {
			Package pack = thisClass.getPackage();
			// package is null for, e.g., arrays
			if (pack != null) {
				importedPackages.add(pack.getName());
			}
		}
		importedPackages.add("java.lang");
		importedPackages.addAll(imports.getImportedPackages());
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

		Set<ClassInfo> importedClasses = getImportedClasses().stream().map(clazz -> new ClassInfo(clazz.getName())).collect(Collectors.toSet());
		Set<ClassInfo> topLevelClassesInPackages = getTopLevelClassesInPackages(getImportedPackages());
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
			Arrays.stream(contextClass.getDeclaredClasses())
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

	private static class ClassIndex
	{
		private final SetMultimap<String, ClassInfo>	topLevelClassInfosByPackageNames	= HashMultimap.create();
		private final Set<String>						packageNames;
		private final MultiStringMatcher<ClassInfo>		classesByUnqualifiedNames			= new MultiStringMatcher<>();

		ClassIndex() {
			int parallelism = Math.max(1, Runtime.getRuntime().availableProcessors() / 2);
			ExecutorService executorService = Executors.newFixedThreadPool(parallelism);
			try (ScanResult scanResult = new ClassGraph()
				.enableSystemJarsAndModules()
				.enableClassInfo()
				.ignoreClassVisibility()
				.removeTemporaryFilesAfterScan()
				.scan(executorService, parallelism)) {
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
