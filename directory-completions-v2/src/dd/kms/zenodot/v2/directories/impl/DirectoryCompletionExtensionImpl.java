package dd.kms.zenodot.v2.directories.impl;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.grammar.GrammarBuilder;
import dd.kms.zenodot.v2.directories.DirectoryCompletionExtension;
import dd.kms.zenodot.v2.directories.FileDirectoryStructure;
import dd.kms.zenodot.v2.directories.PathDirectoryStructure;
import dd.kms.zenodot.v2.directories.impl.completionproviders.*;
import dd.kms.zenodot.v2.java.api.ResolverBuilder;
import dd.kms.zenodot.v2.java.api.completion.CallerContext;
import dd.kms.zenodot.v2.java.api.completion.StringLiteralCompletionProvider;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Executable;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Set;

public class DirectoryCompletionExtensionImpl implements DirectoryCompletionExtension
{
	private FileDirectoryStructure	fileDirectoryStructure	= FileDirectoryStructure.DEFAULT;
	private PathDirectoryStructure	pathDirectoryStructure	= PathDirectoryStructure.DEFAULT;
	private Set<CompletionTarget>	completionTargets		= ImmutableSet.of();
	private List<String>			favoritePaths			= ImmutableList.of();
	private List<URI>				favoriteUris			= ImmutableList.of();

	@Override
	public DirectoryCompletionExtension fileDirectoryStructure(FileDirectoryStructure fileDirectoryStructure) {
		this.fileDirectoryStructure = fileDirectoryStructure;
		return this;
	}

	@Override
	public DirectoryCompletionExtension pathDirectoryStructure(PathDirectoryStructure pathDirectoryStructure) {
		this.pathDirectoryStructure = pathDirectoryStructure;
		return this;
	}

	@Override
	public DirectoryCompletionExtension completionTargets(CompletionTarget... completionTargets) {
		this.completionTargets = ImmutableSet.copyOf(completionTargets);
		return this;
	}

	@Override
	public DirectoryCompletionExtension favoritePaths(List<String> favoritePaths) {
		this.favoritePaths = ImmutableList.copyOf(favoritePaths);
		return this;
	}

	@Override
	public DirectoryCompletionExtension favoriteUris(List<URI> favoriteUris) {
		this.favoriteUris = ImmutableList.copyOf(favoriteUris);
		return this;
	}

	@Override
	public void configure(GrammarBuilder grammar, ResolverBuilder resolver) {
		for (CompletionTarget completionTarget : completionTargets) {
			configure(resolver, completionTarget);
		}
	}

	private void configure(ResolverBuilder resolver, CompletionTarget completionTarget) {
		switch (completionTarget) {
			case FILE_CREATION:
				configureFileConstructors(resolver);
				break;
			case PATH_CREATION:
				configurePathCreation(resolver);
				break;
			case PATH_RESOLUTION:
				configurePathResolution(resolver);
				break;
			case URI_CREATION:
				configureUriCreation(resolver);
				break;
			default:
				throw new IllegalArgumentException("Unsupported completion target: " + completionTarget);
		}
	}

	private void configureFileConstructors(ResolverBuilder resolver) {
		try {
			configureSimpleFileConstructor(resolver);
			configureFileConstructorRelativeToParentPath(resolver);
			configureFileConstructorRelativeToParentFile(resolver);
		} catch (NoSuchMethodException e) {
			throw new IllegalStateException(e);
		}
	}

	private void configureSimpleFileConstructor(ResolverBuilder resolver) throws NoSuchMethodException {
		Executable fileConstructor = File.class.getConstructor(String.class);
		StringLiteralCompletionProvider completionProvider = new AbsoluteFileDirectoryCompletionProvider(fileDirectoryStructure, favoritePaths);
		resolver.stringLiteralCompletionProvider(fileConstructor, 0, completionProvider);
	}

	private void configureFileConstructorRelativeToParentPath(ResolverBuilder resolver) throws NoSuchMethodException {
		Executable fileConstructor = File.class.getConstructor(String.class, String.class);
		StringLiteralCompletionProvider completionProviderParameter0 = new AbsoluteFileDirectoryCompletionProvider(fileDirectoryStructure, favoritePaths);
		StringLiteralCompletionProvider completionProviderParameter1 = new AbstractRelativeFileDirectoryCompletionProvider(fileDirectoryStructure, favoritePaths) {
			@Override
			@Nullable
			protected File getRootFile(CallerContext callerContext) throws IOException {
				String rootFilePath = callerContext.getParameter(0, String.class, "parent path");
				return fileDirectoryStructure.getFile(rootFilePath);
			}
		};
		resolver.stringLiteralCompletionProvider(fileConstructor, 0, completionProviderParameter0);
		resolver.stringLiteralCompletionProvider(fileConstructor, 1, completionProviderParameter1);
	}

	private void configureFileConstructorRelativeToParentFile(ResolverBuilder resolver) throws NoSuchMethodException {
		Executable fileConstructor = File.class.getConstructor(File.class, String.class);
		StringLiteralCompletionProvider completionProviderParameter1 = new AbstractRelativeFileDirectoryCompletionProvider(fileDirectoryStructure, favoritePaths) {
			@Override
			@Nullable
			protected File getRootFile(CallerContext callerContext) {
				return callerContext.getParameter(0, File.class, "parent file");
			}
		};
		resolver.stringLiteralCompletionProvider(fileConstructor, 1, completionProviderParameter1);
	}

	private void configurePathCreation(ResolverBuilder resolver) {
		try {
			configurePathCreationViaPaths(resolver);
			configurePathCreationViaFileSystem(resolver);
		} catch (NoSuchMethodException e) {
			throw new IllegalStateException(e);
		}
	}

	private void configurePathCreationViaPaths(ResolverBuilder resolver) throws NoSuchMethodException {
		Executable pathsGet = Paths.class.getMethod("get", String.class, String[].class);
		StringLiteralCompletionProvider completionProviderParameter0 = new AbsolutePathDirectoryCompletionProvider(pathDirectoryStructure, favoritePaths, callerContext -> pathDirectoryStructure.getDefaultFileSystem());
		StringLiteralCompletionProvider completionProviderParameter1 = new AbstractRelativePathDirectoryCompletionProvider(pathDirectoryStructure, favoritePaths, callerContext -> pathDirectoryStructure.getDefaultFileSystem()) {
			@Override
			protected Path getRootFile(CallerContext callerContext) throws IOException {
				String rootFilePath = callerContext.getParameter(0, String.class, "parent path");
				return pathDirectoryStructure.getFile(FileSystems.getDefault(), rootFilePath);
			}
		};
		resolver.stringLiteralCompletionProvider(pathsGet, 0, completionProviderParameter0);
		resolver.stringLiteralCompletionProvider(pathsGet, 1, completionProviderParameter1);
	}

	private void configurePathCreationViaFileSystem(ResolverBuilder resolver) throws NoSuchMethodException {
		Executable fileSystemGetPath = FileSystem.class.getMethod("getPath", String.class, String[].class);
		StringLiteralCompletionProvider completionProviderParameter0 = new AbsolutePathDirectoryCompletionProvider(pathDirectoryStructure, favoritePaths, AbstractPathDirectoryCompletionProvider::getCallerFileSystem);
		StringLiteralCompletionProvider completionProviderParameter1 = new AbstractRelativePathDirectoryCompletionProvider(pathDirectoryStructure, favoritePaths, AbstractPathDirectoryCompletionProvider::getCallerFileSystem) {
			@Override
			protected Path getRootFile(CallerContext callerContext) throws IOException {
				String rootFilePath = callerContext.getParameter(0, String.class, "parent path");
				return pathDirectoryStructure.getFile(getFileSystem(callerContext), rootFilePath);
			}
		};
		resolver.stringLiteralCompletionProvider(fileSystemGetPath, 0, completionProviderParameter0);
		resolver.stringLiteralCompletionProvider(fileSystemGetPath, 1, completionProviderParameter1);
	}

	private void configurePathResolution(ResolverBuilder resolver) {
		try {
			configurePathChildResolution(resolver);
			configurePathSiblingResolution(resolver);
		} catch (NoSuchMethodException e) {
			throw new IllegalStateException(e);
		}
	}

	private void configurePathChildResolution(ResolverBuilder resolver) throws NoSuchMethodException {
		Executable pathResolve = Path.class.getMethod("resolve", String.class);
		StringLiteralCompletionProvider completionProviderParameter0 = new AbstractRelativePathDirectoryCompletionProvider(pathDirectoryStructure, favoritePaths, AbstractPathDirectoryCompletionProvider::getCallerFileSystem) {
			@Override
			protected Path getRootFile(CallerContext callerContext) {
				return callerContext.getCaller(Path.class, "parent path");
			}
		};
		resolver.stringLiteralCompletionProvider(pathResolve, 0, completionProviderParameter0);
	}

	private void configurePathSiblingResolution(ResolverBuilder resolver) throws NoSuchMethodException {
		Executable pathResolveSibling = Path.class.getMethod("resolveSibling", String.class);
		StringLiteralCompletionProvider completionProviderParameter0 = new AbstractRelativePathDirectoryCompletionProvider(pathDirectoryStructure, favoritePaths, AbstractPathDirectoryCompletionProvider::getCallerFileSystem) {
			@Override
			protected Path getRootFile(CallerContext callerContext) throws IOException {
				Path siblingPath = callerContext.getCaller(Path.class, "sibling path");
				Path parentPath = pathDirectoryStructure.getParent(siblingPath);
				if (parentPath == null) {
					throw new IllegalStateException("Cannot resolve sibling of root path");
				}
				return parentPath;
			}
		};
		resolver.stringLiteralCompletionProvider(pathResolveSibling, 0, completionProviderParameter0);
	}

	private void configureUriCreation(ResolverBuilder resolver) {
		try {
			configureUriCreation1String(resolver);
			configureUriCreation3Strings(resolver);
			configureUriCreation4Strings(resolver);
			configureUriCreation5Strings(resolver);
			configureUriCreation6Strings1Int(resolver);
			configureUriCreationFactory(resolver);
		} catch (NoSuchMethodException e) {
			throw new IllegalStateException(e);
		}
	}

	private void configureUriCreation1String(ResolverBuilder resolver) throws NoSuchMethodException {
		Executable constructor = URI.class.getConstructor(String.class);
		StringLiteralCompletionProvider completionProviderParameter0 = new AbstractUriDirectoryCompletionProvider(pathDirectoryStructure, favoriteUris, URI::toString, true) {
			@Nullable
			@Override
			protected URI doGetParent(@Nullable String parentPath, CallerContext callerContext) throws Exception {
				if (parentPath == null) {
					return null;
				}
				return new URI(parentPath);
			}
		};
		resolver.stringLiteralCompletionProvider(constructor, 0, completionProviderParameter0);
	}

	private void configureUriCreation3Strings(ResolverBuilder resolver) throws NoSuchMethodException {
		Executable constructor = URI.class.getConstructor(String.class, String.class, String.class);
		StringLiteralCompletionProvider completionProviderParameter1 = new AbstractUriDirectoryCompletionProvider(pathDirectoryStructure, favoriteUris, URI::getSchemeSpecificPart, false) {
			@Override
			protected URI doGetParent(@Nullable String parentPath, CallerContext callerContext) throws Exception {
				String scheme = callerContext.getParameter(0, String.class, "scheme");
				return new URI(scheme, parentPath, null);
			}
		};
		resolver.stringLiteralCompletionProvider(constructor, 1, completionProviderParameter1);
	}

	private void configureUriCreation4Strings(ResolverBuilder resolver) throws NoSuchMethodException {
		Executable constructor = URI.class.getConstructor(String.class, String.class, String.class, String.class);
		StringLiteralCompletionProvider completionProviderParameter2 = new AbstractUriDirectoryCompletionProvider(pathDirectoryStructure, favoriteUris, URI::getPath, false) {
			@Override
			protected URI doGetParent(@Nullable String parentPath, CallerContext callerContext) throws Exception {
				String scheme = callerContext.getParameter(0, String.class, "scheme");
				String host = callerContext.getParameter(1, String.class, "host");
				return new URI(scheme, host, parentPath, null);
			}
		};
		resolver.stringLiteralCompletionProvider(constructor, 2, completionProviderParameter2);
	}

	private void configureUriCreation5Strings(ResolverBuilder resolver) throws NoSuchMethodException {
		Executable constructor = URI.class.getConstructor(String.class, String.class, String.class, String.class, String.class);
		StringLiteralCompletionProvider completionProviderParameter2 = new AbstractUriDirectoryCompletionProvider(pathDirectoryStructure, favoriteUris, URI::getPath, false) {
			@Override
			protected URI doGetParent(@Nullable String parentPath, CallerContext callerContext) throws Exception {
				String scheme = callerContext.getParameter(0, String.class, "scheme");
				String host = callerContext.getParameter(1, String.class, "host");
				return new URI(scheme, host, parentPath, null);
			}
		};
		resolver.stringLiteralCompletionProvider(constructor, 2, completionProviderParameter2);
	}

	private void configureUriCreation6Strings1Int(ResolverBuilder resolver) throws NoSuchMethodException {
		Executable constructor = URI.class.getConstructor(String.class, String.class, String.class, int.class, String.class, String.class, String.class);
		StringLiteralCompletionProvider completionProviderParameter4 = new AbstractUriDirectoryCompletionProvider(pathDirectoryStructure, favoriteUris, URI::getPath, false) {
			@Override
			protected URI doGetParent(@Nullable String parentPath, CallerContext callerContext) throws Exception {
				String scheme = callerContext.getParameter(0, String.class, "scheme");
				String userInfo = callerContext.getParameter(1, String.class, "user info");
				String host = callerContext.getParameter(2, String.class, "host");
				int port = callerContext.getParameter(3, Integer.class, "port");
				return new URI(scheme, userInfo, host, port, parentPath, null, null);
			}
		};
		resolver.stringLiteralCompletionProvider(constructor, 4, completionProviderParameter4);
	}

	private void configureUriCreationFactory(ResolverBuilder resolver) throws NoSuchMethodException {
		Executable createUri = URI.class.getMethod("create", String.class);
		StringLiteralCompletionProvider completionProviderParameter0 = new AbstractUriDirectoryCompletionProvider(pathDirectoryStructure, favoriteUris, URI::toString, true) {
			@Nullable
			@Override
			protected URI doGetParent(@Nullable String parentPath, CallerContext callerContext) {
				if (parentPath == null) {
					return null;
				}
				return URI.create(parentPath);
			}
		};
		resolver.stringLiteralCompletionProvider(createUri, 0, completionProviderParameter0);
	}
}
