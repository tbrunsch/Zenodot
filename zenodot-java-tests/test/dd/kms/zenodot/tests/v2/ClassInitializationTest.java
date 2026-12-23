package dd.kms.zenodot.tests.v2;

import dd.kms.zenodot.v2.core.access.AccessListener;
import dd.kms.zenodot.v2.java.api.CodeParser;
import dd.kms.zenodot.v2.java.api.EvaluationException;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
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
		AccessListener denyingListener = access -> {
			throw new SecurityException("denied");
		};
		CodeParser denyingParser = createParser(denyingListener);
		ExpressionParser denyingExpressionParser = createExpressionParser(denyingListener);

		// analysis: naming the class, and reading a static field, whose value analysis runs do not read
		denyingParser.getConstructs(CLASS_NAME + " target = null; int v = " + CLASS_NAME + ".value; return target;", null);
		assertFalse(INITIALIZED.get(), "initialized by analysis");

		// code completion
		String text = CLASS_NAME + ".val";
		denyingExpressionParser.getCompletions(text, text.length(), null);
		assertFalse(INITIALIZED.get(), "initialized by code completion");

		for (EvaluationMode mode : EvaluationMode.values()) {
			ExpressionParser parser = Parsers.createExpressionParser(ParserSettingsBuilder.create().evaluationMode(mode).build());
			String fieldPrefix = CLASS_NAME + ".obj";
			assertFalse(parser.getCompletions(fieldPrefix, fieldPrefix.length(), null).isEmpty());
			assertFalse(INITIALIZED.get(), "initialized by code completion for a field with a reference type");
		}

		// execution without access to a member
		CodeParser allowingParser = createParser(access -> {});
		allowingParser.evaluate(CLASS_NAME + " target = null; Object o = (" + CLASS_NAME + ") null; return o;", null);
		assertFalse(INITIALIZED.get(), "initialized by a declaration or a cast");

		// imports, and the analysis of a statically imported field
		allowingParser.evaluate("import " + CLASS_NAME + "; import static " + CLASS_NAME + ".*; return 1;", null);
		denyingParser.getConstructs("import static " + CLASS_NAME + ".*; int v = value;", null);
		assertFalse(INITIALIZED.get(), "initialized by an import");

		// a denied access does not initialize the class, neither does the analysis before the execution
		assertThrows(EvaluationException.class, () -> denyingExpressionParser.evaluate(CLASS_NAME + ".value", null));
		assertFalse(INITIALIZED.get(), "initialized by a denied access");

		// an allowed access initializes the class after the listener has been called
		List<Boolean> initializedBeforeAccess = new ArrayList<>();
		ExpressionParser recordingParser = createExpressionParser(access -> initializedBeforeAccess.add(INITIALIZED.get()));
		assertEquals(5, recordingParser.evaluate(CLASS_NAME + ".value", null));
		assertEquals(1, initializedBeforeAccess.size());
		assertFalse(initializedBeforeAccess.get(0));
		assertTrue(INITIALIZED.get());
	}

	private static CodeParser createParser(AccessListener listener) {
		return Parsers.createCodeParser(ParserSettingsBuilder.create()
			.extension((grammar, resolver) -> resolver.accessListener(listener))
			.build());
	}

	private static ExpressionParser createExpressionParser(AccessListener listener) {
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

	public static int		value	= 5;
	public static Object	object	= "value";
}
