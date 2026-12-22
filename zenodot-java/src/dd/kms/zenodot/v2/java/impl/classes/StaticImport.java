package dd.kms.zenodot.v2.java.impl.classes;

import dd.kms.zenodot.v2.core.common.Nullable;

/**
 * A static import of the members named {@link #getMemberName()} of a class, or of all its static members if the
 * name is {@code null}
 */
public final class StaticImport
{
	private final Class<?>	importingClass;
	@Nullable
	private final String	memberName;
	private final String	source;

	StaticImport(Class<?> importingClass, @Nullable String memberName, String source) {
		this.importingClass = importingClass;
		this.memberName = memberName;
		this.source = source;
	}

	/**
	 * The class whose static members are imported
	 */
	public Class<?> getImportingClass() {
		return importingClass;
	}

	@Nullable
	public String getMemberName() {
		return memberName;
	}

	public boolean isOnDemand() {
		return memberName == null;
	}

	public boolean imports(String name) {
		return memberName == null || memberName.equals(name);
	}

	public String getSource() {
		return source;
	}
}
