package dd.kms.zenodot.v2.java.impl.classes;

/**
 * A class that a simple name refers to, together with a description of the import that makes it visible, e.g.
 * "imported by the settings"
 */
public final class ImportedClass
{
	private final Class<?>	importedClass;
	private final String	source;

	ImportedClass(Class<?> importedClass, String source) {
		this.importedClass = importedClass;
		this.source = source;
	}

	public Class<?> getImportedClass() {
		return importedClass;
	}

	public String getSimpleName() {
		return importedClass.getSimpleName();
	}

	public String getSource() {
		return source;
	}

	@Override
	public String toString() {
		String canonicalName = importedClass.getCanonicalName();
		return (canonicalName != null ? canonicalName : importedClass.getName()) + " (" + source + ")";
	}
}
