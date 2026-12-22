package dd.kms.zenodot.v2.java.api.settings;

import com.google.common.collect.ImmutableSet;

import java.util.Set;

/**
 * Imported classes, packages and static members. Imported classes can be referenced by their simple names, as
 * can all classes of imported packages. The static members (fields, methods and member types) of the classes
 * in {@link #getStaticMemberClasses()} can be referenced by their simple names as well.<br>
 * <br>
 * These imports count as if they were written at the start of the script, so Java's rules for conflicting and
 * ambiguous imports apply to them together with the imports of the script.
 */
public final class Imports
{
	public static final Imports	NONE	= new Imports(ImmutableSet.of(), ImmutableSet.of(), ImmutableSet.of());

	private final Set<Class<?>>	importedClasses;
	private final Set<String>	importedPackages;
	private final Set<Class<?>>	staticMemberClasses;

	public Imports(Set<Class<?>> importedClasses, Set<String> importedPackages, Set<Class<?>> staticMemberClasses) {
		this.importedClasses = ImmutableSet.copyOf(importedClasses);
		this.importedPackages = ImmutableSet.copyOf(importedPackages);
		this.staticMemberClasses = ImmutableSet.copyOf(staticMemberClasses);
	}

	public Set<Class<?>> getImportedClasses() {
		return importedClasses;
	}

	public Set<String> getImportedPackages() {
		return importedPackages;
	}

	/**
	 * The classes whose static members are imported on demand, like {@code import static a.b.C.*;}
	 */
	public Set<Class<?>> getStaticMemberClasses() {
		return staticMemberClasses;
	}
}
