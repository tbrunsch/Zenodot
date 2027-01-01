package dd.kms.zenodot.v2.java.api.tags;

import java.util.regex.Pattern;

/**
 * One package such as {@code com.example}, or a package with all its subpackages such as {@code com.example.**}
 */
public final class PackagePattern
{
	private static final String		NAME				= "\\p{javaJavaIdentifierStart}\\p{javaJavaIdentifierPart}*";
	private static final Pattern	PACKAGE_NAME		= Pattern.compile(NAME + "(?:\\." + NAME + ")*");
	private static final String		WITH_SUBPACKAGES	= ".**";

	private final String	packageName;
	private final boolean	withSubpackages;

	private PackagePattern(String packageName, boolean withSubpackages) {
		this.packageName = packageName;
		this.withSubpackages = withSubpackages;
	}

	/**
	 * Does not check whether the package exists
	 *
	 * @throws IllegalArgumentException if the text has another form, e.g. {@code com.example.*} or {@code **}
	 */
	public static PackagePattern parse(String text) {
		boolean withSubpackages = text.endsWith(WITH_SUBPACKAGES);
		String packageName = withSubpackages ? text.substring(0, text.length() - WITH_SUBPACKAGES.length()) : text;
		if (!PACKAGE_NAME.matcher(packageName).matches()) {
			throw new IllegalArgumentException("'" + text + "' is not correct. Expected 'com.example' for one package or 'com.example.**' for a package with all its subpackages.");
		}
		return new PackagePattern(packageName, withSubpackages);
	}

	public boolean matches(String packageName) {
		return packageName.equals(this.packageName) || withSubpackages && packageName.startsWith(this.packageName + ".");
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof PackagePattern && toString().equals(o.toString());
	}

	@Override
	public int hashCode() {
		return toString().hashCode();
	}

	@Override
	public String toString() {
		return packageName + (withSubpackages ? WITH_SUBPACKAGES : "");
	}
}
