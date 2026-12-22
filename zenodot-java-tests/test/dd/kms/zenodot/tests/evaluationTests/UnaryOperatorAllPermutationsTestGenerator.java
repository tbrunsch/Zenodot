package dd.kms.zenodot.tests.evaluationTests;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

/**
 * This class generates the test {@link UnaryOperatorAllPermutationsTest} and writes it to the console.
 */
public class UnaryOperatorAllPermutationsTestGenerator
{
	private static final String	TEST_CODE_TEMPLATE_FILE_NAME	= "UnaryOperatorAllPermutationsTestTemplate.java";
	private static final String	TEST_CLASS_NAME					= "UnaryOperatorAllPermutationsTest";
	private static final String	TEST_BUILDER_NAME				= "testBuilder";
	private static final String	TEST_INSTANCE_CLASS_NAME		= "TestClass";
	private static final String	TEST_INSTANCE_NAME				= "testInstance";

	public static void main(String[] args) throws IOException {
		List<String> testCollectionMethodCallLines = new ArrayList<>();
		List<String> testCollectionMethodLines = new ArrayList<>();

		addPrefixOperatorsWithAssignmentTests(testCollectionMethodCallLines, testCollectionMethodLines);
		addSignOperatorTests(testCollectionMethodCallLines, testCollectionMethodLines);
		addNegationOperatorTests(testCollectionMethodCallLines, testCollectionMethodLines);

		String successfulTests = String.join("\r\n", testCollectionMethodCallLines);
		String testsWithError = String.join("\r\n", testCollectionMethodLines);

		String testCode = createTestCode(successfulTests, testsWithError);

		System.out.print(testCode);
	}

	private static void addPrefixOperatorsWithAssignmentTests(List<String> testCollectionMethodCallLines, List<String> testCollectionMethodLines) {
		createTestCollectionMethod(
			"collectTestDataForPrefixOperatorsWithAssignment",
			testCollectionMethodCallLines,
			testCollectionMethodLines,
			(successfulTestLines, testWithErrorLines) -> addPrefixOperatorsWithAssignmentTests("++", successfulTestLines, testWithErrorLines),
			(successfulTestLines, testWithErrorLines) -> addPrefixOperatorsWithAssignmentTests("--", successfulTestLines, testWithErrorLines)
		);
	}

	private static void addSignOperatorTests(List<String> testCollectionMethodCallLines, List<String> testCollectionMethodLines) {
		createTestCollectionMethod(
			"collectTestDataForSignOperators",
			testCollectionMethodCallLines,
			testCollectionMethodLines,
			(successfulTestLines, testWithErrorLines) -> addSignOperatorTests("+", successfulTestLines, testWithErrorLines),
			(successfulTestLines, testWithErrorLines) -> addSignOperatorTests("-", successfulTestLines, testWithErrorLines)
		);
	}

	private static void addNegationOperatorTests(List<String> testCollectionMethodCallLines, List<String> testCollectionMethodLines) {
		createTestCollectionMethod(
			"collectTestDataForNegationOperators",
			testCollectionMethodCallLines,
			testCollectionMethodLines,
			(successfulTestLines, testWithErrorLines) -> addNegationOperatorTests("!",  successfulTestLines, testWithErrorLines, Type.BOOLEAN::equals),
			(successfulTestLines, testWithErrorLines) -> addNegationOperatorTests("~",  successfulTestLines, testWithErrorLines, Type::isIntegerType)
		);
	}

	private static void createTestCollectionMethod(String collectionMethodName, List<String> testCollectionMethodCallLines, List<String> testCollectionMethodLines, TestCaseLineProviders... testCaseLineProviders) {
		String testCollectionMethodCallLine = createTestCollectionCallLine(collectionMethodName);
		testCollectionMethodCallLines.add(testCollectionMethodCallLine);

		List<String> successfulTestLines = new ArrayList<>();
		List<String> testWithErrorLines = new ArrayList<>();
		for (TestCaseLineProviders testCaseLineProvider : testCaseLineProviders) {
			testCaseLineProvider.addTestLines(successfulTestLines, testWithErrorLines);
		}

		String testCollectionMethodSignatureLine = createTestCollectionSignatureLine(collectionMethodName);
		testCollectionMethodLines.add("");
		testCollectionMethodLines.add(testCollectionMethodSignatureLine);
		testCollectionMethodLines.addAll(successfulTestLines);
		testCollectionMethodLines.add("");
		testCollectionMethodLines.addAll(testWithErrorLines);
		testCollectionMethodLines.add("\t}");
	}

	private static void addPrefixOperatorsWithAssignmentTests(String operator, List<String> successfulTestLines, List<String> testWithErrorLines) {
		addTestBuilderLine(successfulTestLines);
		addTestBuilderLine(testWithErrorLines);
		for (Type type : Type.values()) {
			boolean success = type.isNumeric();

			String varName = type.getVariableNameForAssignment();
			addSuccessfulTestOrTestWithError(operator, varName, successfulTestLines, testWithErrorLines, success);

			if (type.isPrimitive()) {
				String boxedVarName = type.getBoxedVariableNameForAssignment();
				addSuccessfulTestOrTestWithError(operator, boxedVarName, successfulTestLines, testWithErrorLines, success);
			}
		}
		successfulTestLines.add("\t\t;\n");
		testWithErrorLines.add("\t\t;\n");
	}

	private static void addSignOperatorTests(String operator, List<String> successfulTestLines, List<String> testWithErrorLines) {
		addTestBuilderLine(successfulTestLines);
		addTestBuilderLine(testWithErrorLines);
		for (Type type : Type.values()) {
			boolean success = type.isNumeric();

			String varName = type.getVariableName();
			addSuccessfulTestOrTestWithError(operator, varName, successfulTestLines, testWithErrorLines, success);

			if (type.isPrimitive()) {
				String boxedVarName = type.getBoxedVariableName();
				addSuccessfulTestOrTestWithError(operator, boxedVarName, successfulTestLines, testWithErrorLines, success);
			}
		}
		successfulTestLines.add("\t\t;\n");
		testWithErrorLines.add("\t\t;\n");
	}

	private static void addNegationOperatorTests(String operator, List<String> successfulTestLines, List<String> testWithErrorLines, Predicate<Type> successPredicate) {
		addTestBuilderLine(successfulTestLines);
		addTestBuilderLine(testWithErrorLines);
		for (Type type : Type.values()) {
			boolean success = successPredicate.test(type);

			String varName = type.getVariableName();
			addSuccessfulTestOrTestWithError(operator, varName, successfulTestLines, testWithErrorLines, success);

			if (type.isPrimitive()) {
				String boxedVarName = type.getBoxedVariableName();
				addSuccessfulTestOrTestWithError(operator, boxedVarName, successfulTestLines, testWithErrorLines, success);
			}
		}
		successfulTestLines.add("\t\t;\n");
		testWithErrorLines.add("\t\t;\n");
	}

	private static String createTestCollectionCallLine(String methodName) {
		return "\t\t" + methodName + "(" + TEST_BUILDER_NAME + ", " + TEST_INSTANCE_NAME + ");";
	}

	private static String createTestCollectionSignatureLine(String methodName) {
		return "\tprivate static void " + methodName + "(EvaluationTestBuilder " + TEST_BUILDER_NAME + ", " + TEST_INSTANCE_CLASS_NAME + " " + TEST_INSTANCE_NAME + ") {";
	}

	private static void addTestBuilderLine(List<String> lines) {
		String testBuilderLine = createTestBuilderLine();
		lines.add(testBuilderLine);
	}

	private static String createTestBuilderLine() {
		return "\t\t" + TEST_BUILDER_NAME;
	}

	private static void addSuccessfulTestOrTestWithError(String operator, String variableName, List<String> successfulTestLines, List<String> testWithErrorLines, boolean success) {
		if (success) {
			addSuccessfulTest(operator, variableName, successfulTestLines);
		} else {
			addTestWithError(operator, variableName, testWithErrorLines);
		}
	}

	private static void addSuccessfulTest(String operator, String variableName, List<String> successfulTestLines) {
		String testLine = createSuccessfulTestLine(operator, variableName);
		successfulTestLines.add(testLine);
	}

	private static String createSuccessfulTestLine(String operator, String variableName) {
		return "\t\t\t.addTest(\"" + operator + variableName + "\",\t" + operator + TEST_INSTANCE_NAME + "." + variableName + ")";
	}

	private static void addTestWithError(String operator, String variableName, List<String> testWithErrorLines) {
		String testLine = createTestWithErrorLine(operator, variableName);
		testWithErrorLines.add(testLine);
	}

	private static String createTestWithErrorLine(String operator, String variableName) {
		return "\t\t\t.addTestWithError(\"" + operator + variableName + "\", SemanticException.class)";
	}

	private static String createTestCode(String testCollectionMethodCalls, String testCollectionMethods) throws IOException {
		String testCodeTemplate = loadTestCodeTemplate();
		return testCodeTemplate
			.replace("$TEST_PACKAGE$",					UnaryOperatorAllPermutationsTestGenerator.class.getPackage().getName())
			.replace("$CLASS_NAME$",						TEST_CLASS_NAME)
			.replace("$TEST_BUILDER_NAME$",				TEST_BUILDER_NAME)
			.replace("$TEST_INSTANCE_CLASS$",				TEST_INSTANCE_CLASS_NAME)
			.replace("$TEST_INSTANCE_NAME$",				TEST_INSTANCE_NAME)
			.replace("$TEST_COLLECTION_METHOD_CALLS$",	testCollectionMethodCalls)
			.replace("$TEST_COLLECTION_METHODS$",			testCollectionMethods)
			.replace("$BOOLEAN_VARIABLE$",			Type.BOOLEAN.getVariableName())
			.replace("$CHAR_VARIABLE$",				Type.CHAR.getVariableName())
			.replace("$BYTE_VARIABLE$",				Type.BYTE.getVariableName())
			.replace("$SHORT_VARIABLE$",				Type.SHORT.getVariableName())
			.replace("$INT_VARIABLE$",				Type.INT.getVariableName())
			.replace("$LONG_VARIABLE$",				Type.LONG.getVariableName())
			.replace("$FLOAT_VARIABLE$",				Type.FLOAT.getVariableName())
			.replace("$DOUBLE_VARIABLE$",				Type.DOUBLE.getVariableName())
			.replace("$BOOLEAN_VARIABLE_BOXED$",		Type.BOOLEAN.getBoxedVariableName())
			.replace("$CHAR_VARIABLE_BOXED$",			Type.CHAR.getBoxedVariableName())
			.replace("$BYTE_VARIABLE_BOXED$",			Type.BYTE.getBoxedVariableName())
			.replace("$SHORT_VARIABLE_BOXED$",		Type.SHORT.getBoxedVariableName())
			.replace("$INT_VARIABLE_BOXED$",			Type.INT.getBoxedVariableName())
			.replace("$LONG_VARIABLE_BOXED$",			Type.LONG.getBoxedVariableName())
			.replace("$FLOAT_VARIABLE_BOXED$",		Type.FLOAT.getBoxedVariableName())
			.replace("$DOUBLE_VARIABLE_BOXED$",		Type.DOUBLE.getBoxedVariableName())
			.replace("$STRING_VARIABLE$",				Type.STRING.getVariableName())
			.replace("$OBJECT_VARIABLE$",				Type.OBJECT.getVariableName())
			.replace("$BOOLEAN_VARIABLE_FOR_ASSIGNMENT$",			Type.BOOLEAN.getVariableNameForAssignment())
			.replace("$CHAR_VARIABLE_FOR_ASSIGNMENT$",				Type.CHAR.getVariableNameForAssignment())
			.replace("$BYTE_VARIABLE_FOR_ASSIGNMENT$",				Type.BYTE.getVariableNameForAssignment())
			.replace("$SHORT_VARIABLE_FOR_ASSIGNMENT$",				Type.SHORT.getVariableNameForAssignment())
			.replace("$INT_VARIABLE_FOR_ASSIGNMENT$",				Type.INT.getVariableNameForAssignment())
			.replace("$LONG_VARIABLE_FOR_ASSIGNMENT$",				Type.LONG.getVariableNameForAssignment())
			.replace("$FLOAT_VARIABLE_FOR_ASSIGNMENT$",				Type.FLOAT.getVariableNameForAssignment())
			.replace("$DOUBLE_VARIABLE_FOR_ASSIGNMENT$",				Type.DOUBLE.getVariableNameForAssignment())
			.replace("$BOOLEAN_VARIABLE_BOXED_FOR_ASSIGNMENT$",		Type.BOOLEAN.getBoxedVariableNameForAssignment())
			.replace("$CHAR_VARIABLE_BOXED_FOR_ASSIGNMENT$",			Type.CHAR.getBoxedVariableNameForAssignment())
			.replace("$BYTE_VARIABLE_BOXED_FOR_ASSIGNMENT$",			Type.BYTE.getBoxedVariableNameForAssignment())
			.replace("$SHORT_VARIABLE_BOXED_FOR_ASSIGNMENT$",		Type.SHORT.getBoxedVariableNameForAssignment())
			.replace("$INT_VARIABLE_BOXED_FOR_ASSIGNMENT$",			Type.INT.getBoxedVariableNameForAssignment())
			.replace("$LONG_VARIABLE_BOXED_FOR_ASSIGNMENT$",			Type.LONG.getBoxedVariableNameForAssignment())
			.replace("$FLOAT_VARIABLE_BOXED_FOR_ASSIGNMENT$",		Type.FLOAT.getBoxedVariableNameForAssignment())
			.replace("$DOUBLE_VARIABLE_BOXED_FOR_ASSIGNMENT$",		Type.DOUBLE.getBoxedVariableNameForAssignment())
			.replace("$STRING_VARIABLE_FOR_ASSIGNMENT$",				Type.STRING.getVariableNameForAssignment())
			.replace("$OBJECT_VARIABLE_FOR_ASSIGNMENT$",				Type.OBJECT.getVariableNameForAssignment());
	}

	private static String loadTestCodeTemplate() throws IOException {
		URL resourceDirectoryUrl = UnaryOperatorAllPermutationsTestGenerator.class.getResource("/");
		URI resourceDirectoryUri;
		try {
			resourceDirectoryUri = resourceDirectoryUrl.toURI();
		} catch (URISyntaxException e) {
			throw new IllegalStateException("Resource URL '" + resourceDirectoryUrl + "' is not valid URI");
		}
		Path resourceDirectory = Paths.get(resourceDirectoryUri);
		Path testCodeTemplateFile = resourceDirectory.resolve(TEST_CODE_TEMPLATE_FILE_NAME);
		return new String(Files.readAllBytes(testCodeTemplateFile));
	}

	@FunctionalInterface
	private interface TestCaseLineProviders
	{
		void addTestLines(List<String> successfulTestLines, List<String> testWithErrorLines);
	}

	private enum Type
	{
		BOOLEAN("bool", TypeOfType.LOGIC),
		CHAR("c", TypeOfType.INTEGER_NUMBER),
		BYTE("b", TypeOfType.INTEGER_NUMBER),
		SHORT("s", TypeOfType.INTEGER_NUMBER, Type.BYTE),
		INT("i", TypeOfType.INTEGER_NUMBER, Type.SHORT, Type.CHAR),
		LONG("l", TypeOfType.INTEGER_NUMBER, Type.INT),
		FLOAT("f", TypeOfType.FLOATING_POINT_NUMBER, Type.LONG),
		DOUBLE("d", TypeOfType.FLOATING_POINT_NUMBER, Type.FLOAT),
		STRING("str", TypeOfType.TEXT),
		OBJECT("o", TypeOfType.OBJECT, Type.BOOLEAN, Type.DOUBLE, Type.STRING)
		;

		private final String variableName;
		private final TypeOfType type;
		private final Type[] assignableTypes;

		Type(String variableName, TypeOfType type, Type... assignableTypes) {
			this.variableName = variableName;
			this.type = type;
			this.assignableTypes = assignableTypes;
		}

		String getVariableName() {
			return variableName;
		}

		String getVariableNameForAssignment() {
			return variableName + "Assignable";
		}

		String getBoxedVariableName() {
			return getVariableName().toUpperCase();
		}

		String getBoxedVariableNameForAssignment() {
			return getVariableNameForAssignment().toUpperCase();
		}

		boolean isIntegerType() {
			return type == TypeOfType.INTEGER_NUMBER;
		}

		boolean isNumeric() {
			switch (type) {
				case INTEGER_NUMBER:
				case FLOATING_POINT_NUMBER:
					return true;
				case LOGIC:
				case TEXT:
				case OBJECT:
					return false;
				default:
					throw new IllegalStateException("Unexpected type: " + type);
			}
		}

		boolean isPrimitive() {
			switch (type) {
				case LOGIC:
				case INTEGER_NUMBER:
				case FLOATING_POINT_NUMBER:
					return true;
				case TEXT:
				case OBJECT:
					return false;
				default:
					throw new IllegalStateException("Unexpected type: " + type);
			}
		}

		boolean isAssignableFrom(Type type) {
			if (this == type) {
				return true;
			}
			return Arrays.stream(assignableTypes).anyMatch(assignableType -> assignableType.isAssignableFrom(type));
		}
	}

	private enum TypeOfType
	{
		LOGIC,
		INTEGER_NUMBER,
		FLOATING_POINT_NUMBER,
		TEXT,
		OBJECT
	}
}
