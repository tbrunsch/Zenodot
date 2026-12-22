package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.access.AccessListener;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Naming a class in a script or reading one of its static fields in an analysis run must not run its static
 * initializer: that would run code that no access listener has seen. The class is initialized on the first access
 * to a static member in an execution run, after the listeners have allowed it.<br>
 * <br>
 * A class is initialized only once per JVM, so this is one test with several steps. No other test may use
 * {@link ClassInitializationTarget}.
 */
public class ClassInitializationTest
{
	private static final String	CLASS_NAME	= "dd.kms.zenodot.tests.v2.ClassInitializationTarget";
	static final AtomicBoolean	INITIALIZED	= new AtomicBoolean();

	@Test
	public void testClassIsInitializedOnlyOnCheckedAccess() throws Exception {
		ExpressionParser denyingParser = createParser(access -> {
			throw new SecurityException("denied");
		});

		// analysis: naming the class, and reading a static field, whose value analysis runs do not read
		denyingParser.getConstructs(CLASS_NAME + " target = null; int v = " + CLASS_NAME + ".value; return target;", true, null);
		assertFalse(INITIALIZED.get(), "initialized by analysis");

		// code completion
		String text = CLASS_NAME + ".val";
		denyingParser.getCompletions(text, text.length(), null);
		assertFalse(INITIALIZED.get(), "initialized by code completion");

		// execution without access to a member
		ExpressionParser allowingParser = createParser(access -> {});
		allowingParser.execute(CLASS_NAME + " target = null; Object o = (" + CLASS_NAME + ") null; return o;", null);
		assertFalse(INITIALIZED.get(), "initialized by a declaration or a cast");

		// imports, and the analysis of a statically imported field
		allowingParser.execute("import " + CLASS_NAME + "; import static " + CLASS_NAME + ".*; return 1;", null);
		denyingParser.getConstructs("import static " + CLASS_NAME + ".*; int v = value;", true, null);
		assertFalse(INITIALIZED.get(), "initialized by an import");

		// a denied access does not initialize the class, neither does the analysis before the execution
		assertThrows(EvaluationException.class, () -> denyingParser.evaluate(CLASS_NAME + ".value", null));
		assertFalse(INITIALIZED.get(), "initialized by a denied access");

		// an allowed access initializes the class after the listener has been called
		List<Boolean> initializedBeforeAccess = new ArrayList<>();
		ExpressionParser recordingParser = createParser(access -> initializedBeforeAccess.add(INITIALIZED.get()));
		assertEquals(5, recordingParser.evaluate(CLASS_NAME + ".value", null));
		assertEquals(1, initializedBeforeAccess.size());
		assertFalse(initializedBeforeAccess.get(0));
		assertTrue(INITIALIZED.get());
	}

	private static ExpressionParser createParser(AccessListener listener) {
		return Parsers.createExpressionParser(ParserSettingsBuilder.create()
			.extension((grammar, resolver) -> resolver.accessListener(listener))
			.build());
	}
}

/**
 * Used only by {@link ClassInitializationTest}
 */
class ClassInitializationTarget
{
	static {
		ClassInitializationTest.INITIALIZED.set(true);
	}

	public static int	value	= 5;
}
