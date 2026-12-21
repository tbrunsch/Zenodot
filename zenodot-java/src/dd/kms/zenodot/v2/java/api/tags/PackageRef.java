package dd.kms.zenodot.v2.java.api.tags;

import java.util.Objects;

/**
 * Refers to a package by its name. Used as construct for tags because {@link Package} objects only exist
 * for packages of loaded classes.
 */
public final class PackageRef
{
	private final String	name;

	public PackageRef(String name) {
		this.name = name;
	}

	public String getName() {
		return name;
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof PackageRef && name.equals(((PackageRef) o).name);
	}

	@Override
	public int hashCode() {
		return Objects.hash(name);
	}

	@Override
	public String toString() {
		return "package " + name;
	}
}
