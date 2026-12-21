package dd.kms.zenodot.v2.directories.impl.completionproviders;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.directories.FileDirectoryStructure;
import dd.kms.zenodot.v2.java.api.completion.CallerContext;

import java.io.File;
import java.io.IOException;
import java.util.List;

public class AbsoluteFileDirectoryCompletionProvider extends AbstractFileDirectoryCompletionProvider
{
	public AbsoluteFileDirectoryCompletionProvider(FileDirectoryStructure fileDirectoryStructure, List<String> favoritePaths) {
		super(fileDirectoryStructure, favoritePaths);
	}

	@Nullable
	@Override
	protected File doGetParent(@Nullable String parentPath, CallerContext callerContext) throws IOException {
		return parentPath != null ? fileDirectoryStructure.getFile(parentPath) : null;
	}
}
