package dd.kms.zenodot.v2.java.api.settings;

import com.google.common.collect.ImmutableSet;

import java.util.Set;

/**
 * Imported classes and packages. Imported classes can be referenced by their simple names, as can all
 * classes of imported packages.
 */
public final class Imports
{
	public static final Imports	NONE	= new Imports(ImmutableSet.of(), ImmutableSet.of());

	private final Set<Class<?>>	importedClasses;
	private final Set<String>	importedPackages;

	public Imports(Set<Class<?>> importedClasses, Set<String> importedPackages) {
		this.importedClasses = ImmutableSet.copyOf(importedClasses);
		this.importedPackages = ImmutableSet.copyOf(importedPackages);
	}

	public Set<Class<?>> getImportedClasses() {
		return importedClasses;
	}

	public Set<String> getImportedPackages() {
		return importedPackages;
	}
}
