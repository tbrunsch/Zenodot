package dd.kms.zenodot.tests.completionTests;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.Iterables;
import dd.kms.zenodot.v2.java.api.ExpressionParser;
import dd.kms.zenodot.v2.java.api.Parsers;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;
import dd.kms.zenodot.v2.java.api.settings.ParserSettings;
import dd.kms.zenodot.v2.java.api.settings.ParserSettingsBuilder;
import dd.kms.zenodot.tests.completionTests.framework.CompletionTest;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class LambdaParserTest
{
	public static Collection<Object> getEvaluationModes() {
		return Arrays.asList(EvaluationMode.values());
	}

	private EvaluationMode	evaluationMode;

	private void init(EvaluationMode evaluationMode) {
		this.evaluationMode = evaluationMode;
	}

	@ParameterizedTest
	@MethodSource("getEvaluationModes")
	public void testSupplier(EvaluationMode evaluationMode) throws Exception {
		init(evaluationMode);
		final long seed = 1234567890L;
		Random random = new Random(seed);
		String completion = getFirstCompletion(Supplier.class, "() -> this.nextDou", random);
		Assertions.assertEquals("nextDouble()", completion);
	}

	@ParameterizedTest
	@MethodSource("getEvaluationModes")
	public void testConsumer(EvaluationMode evaluationMode) throws Exception {
		init(evaluationMode);
		String completion = getFirstCompletion(Consumer.class, "s -> System.out.println(s.equalsI");
		/*
		 * Since it is not clear, that the lambda represents a Consumer<String>, code completion
		 * cannot suggest equalsIgnoreCase().
		 */
		Assertions.assertEquals("equals()", completion);
	}

	@ParameterizedTest
	@MethodSource("getEvaluationModes")
	public void testTypedConsumer(EvaluationMode evaluationMode) throws Exception {
		init(evaluationMode);
		String completion = getFirstCompletion(Consumer.class, "s -> System.out.println(s.equalsI", null, String.class);
		/*
		 * In contrast to testConsumer() we specify that the lambda represents a Consumer<String>. Hence,
		 * code completion should suggest equalsIgnoreCase().
		 */
		Assertions.assertEquals("equalsIgnoreCase()", completion);
	}

	@ParameterizedTest
	@MethodSource("getEvaluationModes")
	public void testBiConsumer(EvaluationMode evaluationMode) throws Exception {
		init(evaluationMode);
		String completion = getFirstCompletion(BiConsumer.class, "(var1, var2) -> Collections.sort(var");
		/*
		 * Since we did not specify the types of var1 and var2, code completion will return the
		 * first best parameter matching "var".
		 */
		Assertions.assertEquals("var1", completion);
	}

	@ParameterizedTest
	@MethodSource("getEvaluationModes")
	public void testTypedBiConsumer(EvaluationMode evaluationMode) throws Exception {
		init(evaluationMode);
		String completion = getFirstCompletion(BiConsumer.class, "(var1, var2) -> Collections.sort(var", null, Set.class, List.class);
		/*
		 * In contrast to testBiConsumer(), we specify that the lambda represents a BiConsumer<Set, List>.
		 * Hence, code completion should prefer "var2" over "var1" because Collections.sort() only accepts List.
		 */
		Assertions.assertEquals("var2", completion);
	}

	private String getFirstCompletion(Class<?> functionalInterface, String lambdaExpression) throws Exception {
		return getFirstCompletion(functionalInterface, lambdaExpression, null);
	}

	private String getFirstCompletion(Class<?> functionalInterface, String lambdaExpression, Object thisValue, Class<?>... parameterTypes) throws Exception {
		ParserSettings parserSettings = ParserSettingsBuilder.create()
			.importClasses(ImmutableList.of(java.util.Collections.class))
			.evaluationMode(evaluationMode)
			.build();
		ExpressionParser lambdaParser = Parsers.createExpressionParserBuilder(parserSettings).createLambdaParser(functionalInterface, parameterTypes);
		List<CodeCompletion> completions = lambdaParser.getCompletions(lambdaExpression, lambdaExpression.length(), thisValue);
		List<CodeCompletion> sortedCompletions = CompletionTest.getSortedCompletions(completions);
		CodeCompletion firstCompletion = Iterables.getFirst(sortedCompletions, null);
		Assertions.assertNotNull(firstCompletion);
		return firstCompletion.getTextToInsert();
	}
}
