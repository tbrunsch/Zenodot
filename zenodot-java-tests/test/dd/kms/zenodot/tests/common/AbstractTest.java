package dd.kms.zenodot.tests.common;

import dd.kms.zenodot.v2.java.api.Variables;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.v2.java.common.AccessModifier;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.fail;

/**
 * This test uses {@link EvaluationMode#STATIC_TYPING} by default.<br>
 * <br>
 * JUnit 5 creates a new instance for every invocation of a parameterized test, so the settings and
 * variables belong to a single test case.
 */
public class AbstractTest<T extends AbstractTest<?>>
{
	public static final boolean	SKIP_UNSTABLE_TESTS	= "true".equalsIgnoreCase(System.getProperty("skipUnstableTests"));

	protected Object						testInstance;
	protected final ParserSettingsBuilder	settingsBuilder			= ParserSettingsBuilder.create()
																			.minimumFieldAccessModifier(AccessModifier.PRIVATE)
																			.minimumMethodAccessModifier(AccessModifier.PRIVATE)
																			.evaluationMode(EvaluationMode.STATIC_TYPING);
	protected final Variables				variables				= Variables.create();

	protected void resetTestInstance() {
		if (testInstance instanceof ResettableTestClass) {
			((ResettableTestClass) testInstance).reset();
		}
	}

	public ParserSettingsBuilder getSettingsBuilder() {
		return settingsBuilder;
	}

	public void createVariable(String name, Object value, boolean isFinal) {
		variables.createVariable(name, value, isFinal);
	}

	public void minimumFieldAccessModifier(AccessModifier minimumAccessModifier) {
		settingsBuilder.minimumFieldAccessModifier(minimumAccessModifier);
	}

	public void minimumMethodAccessModifier(AccessModifier minimumAccessModifier) {
		settingsBuilder.minimumMethodAccessModifier(minimumAccessModifier);
	}

	public void importClasses(String... classNames) {
		try {
			settingsBuilder.importClassesByName(Arrays.asList(classNames));
		} catch (ClassNotFoundException e) {
			fail("ClassNotFoundException: " + e.getMessage());
		}
	}

	public void importPackages(String... packageNames) {
		settingsBuilder.importPackages(Arrays.asList(packageNames));
	}

	public void evaluationMode(EvaluationMode evaluationMode) {
		settingsBuilder.evaluationMode(evaluationMode);
	}

	public void enableConsideringAllClassesForClassCompletions() {
		settingsBuilder.considerAllClassesForClassCompletions(true);
	}

	/**
	 * Kept for compatibility with the tests of Zenodot 1. Zenodot 2 has no parser logger, so this has no
	 * effect.
	 */
	public void stopAtError() {}

	/**
	 * Kept for compatibility with the tests of Zenodot 1. Zenodot 2 has no parser logger, so this has no
	 * effect.
	 */
	public void printLogEntriesAtError() {}
}
