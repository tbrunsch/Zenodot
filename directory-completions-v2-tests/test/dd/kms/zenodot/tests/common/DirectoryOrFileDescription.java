package dd.kms.zenodot.tests.common;

public abstract class DirectoryOrFileDescription
{
	private final String name;

	DirectoryOrFileDescription(String name) {
		this.name = name;
	}

	public String getName() {
		return name;
	}
}
