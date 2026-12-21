package dd.kms.zenodot.tests.completionTests;

import com.google.common.collect.ImmutableList;
import dd.kms.zenodot.tests.common.FileSystemUtils;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTest;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTestBuilder;
import dd.kms.zenodot.tests.completionTests.framework.TestData;
import dd.kms.zenodot.v2.directories.DirectoryCompletionExtension;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;

import java.io.IOException;
import java.net.URI;
import java.nio.file.FileSystem;
import java.util.Collection;
import java.util.List;

public class FavoriteUriCompletionTest extends CompletionTest
{
	private static FileSystem NONE_DEFAULT_FILE_SYSTEM;

	@BeforeAll
	public static void setupFileSystems() throws IOException {
		NONE_DEFAULT_FILE_SYSTEM = DirectoryCompletionTestUtils.createFileSystem("uri");
		FileSystemUtils.setupFileSystem(NONE_DEFAULT_FILE_SYSTEM, DirectoryCompletionTestUtils.ROOT);
	}

	@AfterAll
	public static void closeFileSystems() throws IOException {
		NONE_DEFAULT_FILE_SYSTEM.close();
	}

	public static Collection<Object> getTestData() {
		// see DirectoryCompletionTestUtils.ROOT for the directory hierarchy for which Zenodot provides completions
		return new CompletionTestBuilder()
			.configurator(test -> {
				test.stopAtError();
				test.importClasses("java.net.URI");
				registerUriCompletions(test.getSettingsBuilder());
			})
			.addTest("new URI(\"h", "http://github.com")
			.addTest("new URI(\"http:", "http://github.com")
			.addTest("new URI(\"jimfs://x", "xyz/test")
			.addTest("new URI(\"jimfs://xyz/", "test")
			.addTest("new URI(\"jimfs://uri/zen", "zenodot")
			.addTest("new URI(\"jimfs://uri/zenodot/fr", "framework")					// no favorite
			.addTest("new URI(\"jimfs://uri/zenodot/te", "test/test%20with%20spaces")

			.addTest("new URI(\"http\", \"", "//github.com")
			.addTest("new URI(\"jimfs\", \"//x", "xyz/test")
			.addTest("new URI(\"jimfs\", \"//xyz/", "test")
			.addTest("new URI(\"jimfs\", \"//uri/zen", "zenodot")
			.addTest("new URI(\"jimfs\", \"//uri/zenodot/fr", "framework")	// no favorite
			.addTest("new URI(\"jimfs\", \"//uri/zenodot/te", "test/test with spaces")

			.addTest("new URI(\"jimfs\", \"xyz\", \"/t", "test")
			.addTest("new URI(\"jimfs\", \"uri\", \"/zen", "zenodot")
			.addTest("new URI(\"jimfs\", \"uri\", \"/zenodot/fr", "framework")	// no favorite
			.addTest("new URI(\"jimfs\", \"uri\", \"/zenodot/te", "test/test with spaces")

			.addTest("new URI(\"jimfs\", null, \"xyz\", -1, \"/t", "test")
			.addTest("new URI(\"jimfs\", null, \"uri\", -1, \"/zen", "zenodot")
			.addTest("new URI(\"jimfs\", null, \"uri\", -1, \"/zenodot/fr", "framework")	// no favorite
			.addTest("new URI(\"jimfs\", null, \"uri\", -1, \"/zenodot/te", "test/test with spaces")

			.addTest("URI.create(\"h", "http://github.com")
			.addTest("URI.create(\"http:", "http://github.com")
			.addTest("URI.create(\"jimfs://x", "xyz/test")
			.addTest("URI.create(\"jimfs://xyz/", "test")
			.addTest("URI.create(\"jimfs://uri/zen", "zenodot")
			.addTest("URI.create(\"jimfs://uri/zenodot/fr", "framework")	// no favorite
			.addTest("URI.create(\"jimfs://uri/zenodot/te", "test/test%20with%20spaces")

			.build();
	}

	private static void registerUriCompletions(ParserSettingsBuilder parserSettingsBuilder) {
		List<URI> favoriteUris = ImmutableList.of(
			URI.create("http://github.com"),
			URI.create("jimfs://xyz/test"),
			URI.create("jimfs://uri/zenodot/test/test%20with%20spaces")
		);
		parserSettingsBuilder.extension(DirectoryCompletionExtension.create()
			.completionTargets(DirectoryCompletionExtension.CompletionTarget.URI_CREATION)
			.favoriteUris(favoriteUris));
	}
}
