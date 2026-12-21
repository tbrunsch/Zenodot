package dd.kms.zenodot.v2.directories;

import java.io.File;
import java.io.IOException;
import java.util.List;

public interface FileDirectoryStructure
{
	FileDirectoryStructure DEFAULT	= new dd.kms.zenodot.v2.directories.impl.directories.DefaultFileDirectoryStructure();

	static FileDirectoryStructure cache(FileDirectoryStructure fileDirectoryStructure, long timeUntilEvictionMs) {
		return new dd.kms.zenodot.v2.directories.impl.directories.CachedFileDirectoryStructure(fileDirectoryStructure, timeUntilEvictionMs);
	}

	File getFile(String path) throws IOException;
	File resolve(File parent, String childPath) throws IOException;
	List<File> getChildren(File parent) throws IOException;
	List<File> getRootDirectories() throws IOException;
}
