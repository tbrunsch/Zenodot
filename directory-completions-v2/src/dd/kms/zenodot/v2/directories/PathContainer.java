package dd.kms.zenodot.v2.directories;

import dd.kms.zenodot.v2.directories.common.OptionalCloseable;

import java.nio.file.Path;

public interface PathContainer extends OptionalCloseable
{
	Path getPath();
}
