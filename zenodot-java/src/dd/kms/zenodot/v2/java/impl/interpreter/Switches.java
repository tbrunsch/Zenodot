package dd.kms.zenodot.v2.java.impl.interpreter;

import com.google.common.primitives.Primitives;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.ErrorNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.operators.NumericOperations;
import dd.kms.zenodot.v2.core.parselets.ExpressionStatementNode;
import dd.kms.zenodot.v2.core.parselets.LiteralNode;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.java.api.eval.*;
import dd.kms.zenodot.v2.java.common.GeneralizedField;
import dd.kms.zenodot.v2.java.syntax.nodes.*;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;
import dd.kms.zenodot.v2.java.types.TypeInference;

import java.lang.reflect.Field;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Switch statements, switch expressions and {@code yield}. See the concept, section "switch".
 */
final class Switches
{
	/**
	 * The results of a switch expression that an analysis has found: the expressions after "->" and those of the
	 * {@code yield} statements
	 */
	static final class Results
	{
		/**
		 * The expectation of the switch expression, e.g. the functional interface for a lambda as result
		 */
		final Expectation		expectation;
		final List<Node>		nodes	= new ArrayList<>();
		final List<Value>		values	= new ArrayList<>();

		Results(Expectation expectation) {
			this.expectation = expectation;
		}

		void add(Node node, Value value) {
			nodes.add(node);
			values.add(value);
		}
	}

	/**
	 * What a selector can be (JLS 14.11, without patterns)
	 */
	private enum SelectorKind { PRIMITIVE, STRING, ENUM }

	/**
	 * Keys in the {@link ResolutionCache}, see {@link #getResultTypeKey}
	 */
	private static final String	RESULT_TYPE		= "switch result type";
	private static final String	NAMES_IN_CASES	= "switch names in cases";

	private static final Set<Class<?>>	PRIMITIVE_SELECTOR_TYPES	= new HashSet<>(Arrays.asList(char.class, byte.class, short.class, int.class));

	static Value evaluate(SwitchNode node, Context ctx) {
		Value selector = ctx.evaluateObject(node.getSelector());
		Class<?> selectorClass = ctx.getEffectiveType(selector).toClass();
		Class<?> enumClass = getEnumClass(selectorClass);
		SelectorKind kind = getSelectorKind(selectorClass, enumClass);
		if (kind == null) {
			String typeName = JavaTypes.of(selectorClass).getName();
			throw ctx.typeError(node.getSelector(), "Cannot switch on a value of type '" + typeName + "': the selector must be a char, byte, short or int, a wrapper of them, a String or an enum", selector);
		}
		ctx.checkIsInstanceOfDeclaredType(node.getSelector(), selector);
		// for primitives and wrappers the labels are converted to the primitive type
		Class<?> labelClass = kind == SelectorKind.PRIMITIVE ? Primitives.unwrap(selectorClass) : selectorClass;
		Selector selectorInfo = new Selector(kind, labelClass, enumClass);
		if (!ctx.isExecution()) {
			return analyse(node, ctx, selectorInfo);
		}
		Value result = execute(node, ctx, selector, selectorInfo);
		if (ctx.containsCompletionTarget(node)) {
			// the target is in a case that has not been executed
			analyseBodies(node, ctx.typesOnly(), null);
		}
		return result;
	}

	@Nullable
	private static Class<?> getEnumClass(@Nullable Class<?> selectorClass) {
		if (selectorClass == null) {
			return null;
		}
		if (selectorClass.isEnum()) {
			return selectorClass;
		}
		// the runtime class of a constant with a body is an anonymous subclass of the enum
		Class<?> superclass = selectorClass.getSuperclass();
		return superclass != null && superclass.isEnum() ? superclass : null;
	}

	@Nullable
	private static SelectorKind getSelectorKind(@Nullable Class<?> selectorClass, @Nullable Class<?> enumClass) {
		if (selectorClass == null) {
			return null;
		}
		if (PRIMITIVE_SELECTOR_TYPES.contains(Primitives.unwrap(selectorClass))) {
			return SelectorKind.PRIMITIVE;
		}
		if (selectorClass == String.class) {
			return SelectorKind.STRING;
		}
		return enumClass != null ? SelectorKind.ENUM : null;
	}

	/*
	 * Analysis
	 */

	/**
	 * Checks the labels and analyses all cases types-only. For a switch expression, it also checks that all values
	 * are covered and determines the type.
	 */
	private static Value analyse(SwitchNode node, Context ctx, Selector selector) {
		Set<Object> labelKeys = new HashSet<>();
		boolean hasDefault = false;
		for (SwitchCaseNode switchCase : node.getCases()) {
			if (switchCase.isDefault()) {
				if (hasDefault) {
					throw ctx.error(switchCase, "Duplicate default label");
				}
				hasDefault = true;
			}
			for (Node label : switchCase.getLabels()) {
				Object key = evaluateLabel(ctx, label, selector);
				if (key != Value.INDETERMINATE && !labelKeys.add(key)) {
					throw ctx.error(label, "Duplicate case label");
				}
			}
		}
		Results results = node.isExpression() ? new Results(ctx.getExpectation()) : null;
		analyseBodies(node, ctx.typesOnly(), results);
		if (results == null) {
			return Value.VOID;
		}
		if (!hasDefault) {
			checkCoversAllValues(node, ctx, selector, labelKeys);
		}
		JavaType resultType = getResultType(node, ctx, results);
		List<Object> resultTypeKey = getResultTypeKey(node, ctx);
		if (!ctx.isLenient() && ResolutionCache.isClosed(resultTypeKey)) {
			// for the execution, see getResultTypeForExecution; a lenient analysis may not know all types
			ctx.run.cache.put(node, resultTypeKey, Optional.of(resultType));
		}
		return Value.indeterminate(resultType);
	}

	/**
	 * Analyses the statements of all cases. With ":", the cases share one scope, so a variable declared in one case
	 * is known in the following cases, as in Java.
	 */
	private static void analyseBodies(SwitchNode node, Context ctx, @Nullable Results results) {
		Context bodyCtx = createBodyContext(node, ctx, results);
		for (SwitchCaseNode switchCase : node.getCases()) {
			if (!switchCase.isArrow()) {
				JavaHandlers.evaluateStatements(bodyCtx, switchCase.getStatements());
				continue;
			}
			for (Node statement : switchCase.getStatements()) {
				if (results != null && statement instanceof ExpressionStatementNode) {
					Node expression = ((ExpressionStatementNode) statement).getExpression();
					results.add(expression, bodyCtx.evaluateObject(expression, results.expectation));
				} else {
					JavaHandlers.evaluateStatements(bodyCtx.withNewScope(), Collections.singletonList(statement));
				}
			}
		}
	}

	private static Context createBodyContext(SwitchNode node, Context ctx, @Nullable Results results) {
		JumpTargets jumpTargets = node.isExpression()
			? ctx.getJumpTargets().switchExpressionBody(results != null ? results : new Results(ctx.getExpectation()))
			: ctx.getJumpTargets().switchStatementBody();
		return ctx.withNewScope().withJumpTargets(jumpTargets);
	}

	private static void checkCoversAllValues(SwitchNode node, Context ctx, Selector selector, Set<Object> labelKeys) {
		if (selector.kind != SelectorKind.ENUM) {
			throw ctx.error(node, "The switch expression does not cover all possible values: add a 'default' case");
		}
		// the declared fields are in the order of the declaration, unlike the members found by the scanner
		List<String> missingConstants = Arrays.stream(selector.enumClass.getDeclaredFields())
			.filter(Field::isEnumConstant)
			.map(Field::getName)
			.filter(name -> !labelKeys.contains(name))
			.collect(Collectors.toList());
		if (!missingConstants.isEmpty()) {
			throw ctx.error(node, "The switch expression does not cover all possible values: add a 'default' case or cases for " + String.join(", ", missingConstants));
		}
	}

	/**
	 * Returns the type of a switch expression (JLS 15.28.1): in an assignment or invocation context the target type if
	 * all results can be assigned to it, otherwise the type of the results like for the conditional operator. A cast
	 * is no target for a switch expression (see {@link Expectation}).<br>
	 * There can be several expected types, e.g. an array type and its component type for a variadic parameter. Then the
	 * target type is the only one that all results can be assigned to.
	 */
	private static JavaType getResultType(SwitchNode node, Context ctx, Results results) {
		if (results.values.isEmpty()) {
			throw ctx.error(node, "The switch expression does not have any result expressions");
		}
		List<JavaType> expectedTypes = results.expectation.getExpectedTypes();
		if (results.expectation.getKind() == Expectation.Kind.ASSIGNMENT_OR_INVOCATION && expectedTypes != null) {
			if (expectedTypes.stream().anyMatch(TypeInference::isOpen)) {
				return TypeInference.join(results.values.stream().map(Value::getDeclaredType).collect(Collectors.toList()));
			}
			List<JavaType> targetTypes = expectedTypes.stream()
				.filter(type -> type.toClass() != void.class && canAssignAll(ctx, results, type))
				.collect(Collectors.toList());
			if (targetTypes.size() == 1) {
				return targetTypes.get(0);
			}
		}
		JavaType resultType = JavaTypes.NULL_TYPE;
		for (int i = 0; i < results.values.size(); i++) {
			JavaType type = ctx.getEffectiveType(results.values.get(i));
			resultType = i == 0 ? type : JavaHandlers.getConditionalType(resultType, type);
		}
		return resultType;
	}

	private static boolean canAssignAll(Context ctx, Results results, JavaType targetType) {
		for (int i = 0; i < results.values.size(); i++) {
			try {
				Operators.convertForAssignment(ctx, results.nodes.get(i), results.values.get(i), targetType);
			} catch (NodeException | Signals.UnresolvableUntilRuntime e) {
				return false;
			}
		}
		return true;
	}

	/*
	 * Execution
	 */
	private static Value execute(SwitchNode node, Context ctx, Value selector, Selector selectorInfo) {
		Object selectorObject = selector.getObject();
		if (selectorObject == null) {
			throw new Signals.ScriptException(node.getSelector(), new NullPointerException("Cannot switch on null"));
		}
		Object selectorKey = selectorInfo.kind == SelectorKind.ENUM ? ((Enum<?>) selectorObject).name() : selectorObject;
		List<SwitchCaseNode> cases = node.getCases();
		int entry = findCase(ctx, cases, selectorKey, selectorInfo);
		if (entry < 0) {
			if (node.isExpression()) {
				// as in Java 14 to 20, e.g. for an enum constant that has been added after compilation
				throw new Signals.ScriptException(node, new IncompatibleClassChangeError("No case of the switch expression matches " + selectorObject));
			}
			return Value.VOID;
		}
		Context bodyCtx = createBodyContext(node, ctx, null);
		SwitchCaseNode entryCase = cases.get(entry);
		try {
			if (entryCase.isArrow()) {
				return executeArrowCase(node, ctx, bodyCtx, entryCase);
			}
			declareSkippedVariables(bodyCtx, cases.subList(0, entry));
			for (SwitchCaseNode switchCase : cases.subList(entry, cases.size())) {
				for (Node statement : switchCase.getStatements()) {
					bodyCtx.evaluate(statement);
				}
			}
		} catch (Signals.BreakSignal e) {
			// the analysis has checked that a break statement does not leave a switch expression
			return Value.VOID;
		} catch (Signals.YieldSignal e) {
			if (!node.isExpression()) {
				// a switch statement in a switch expression
				throw e;
			}
			return toResult(node, ctx, e.value);
		}
		if (node.isExpression()) {
			throw ctx.error(node, "The switch expression completes without providing a value");
		}
		return Value.VOID;
	}

	/**
	 * Returns the index of the case that matches the selector, or of the default case, or -1. The labels are
	 * evaluated in text order until one matches.
	 */
	private static int findCase(Context ctx, List<SwitchCaseNode> cases, Object selectorKey, Selector selector) {
		int defaultIndex = -1;
		for (int i = 0; i < cases.size(); i++) {
			SwitchCaseNode switchCase = cases.get(i);
			if (switchCase.isDefault()) {
				defaultIndex = i;
			}
			for (Node label : switchCase.getLabels()) {
				if (selectorKey.equals(evaluateLabel(ctx, label, selector))) {
					return i;
				}
			}
		}
		return defaultIndex;
	}

	private static Value executeArrowCase(SwitchNode node, Context ctx, Context bodyCtx, SwitchCaseNode switchCase) {
		Node statement = switchCase.getStatements().get(0);
		if (node.isExpression() && statement instanceof ExpressionStatementNode) {
			Value value = bodyCtx.evaluateObject(((ExpressionStatementNode) statement).getExpression(), bodyCtx.getExpectation());
			return toResult(node, ctx, value);
		}
		bodyCtx.withNewScope().evaluate(statement);
		if (node.isExpression()) {
			throw bodyCtx.error(statement, "The case of the switch expression completes without providing a value");
		}
		return Value.VOID;
	}

	/**
	 * Converts the value a switch expression yields to the type of the switch expression
	 */
	private static Value toResult(SwitchNode node, Context ctx, Value value) {
		JavaType resultType = getResultTypeForExecution(node, ctx);
		if (resultType == null) {
			// the type could not be determined, e.g. under dynamic typing
			return value.withoutSetter();
		}
		Object object = value.getObject();
		if (resultType.isPrimitive() && NumericOperations.isNumericType(resultType.toClass()) && object != null && object != Value.INDETERMINATE) {
			object = NumericOperations.convert(object, resultType.toClass());
		}
		return Value.of(object, resultType);
	}

	/**
	 * Returns the type of the switch expression. Only the executed case has a value, so the type is determined
	 * types-only from all results. It is cached in the {@link ResolutionCache}, where the analysis also stores the
	 * type it has determined: an execution after an analysis does not determine it again, and a compiled text
	 * determines it once for all its executions (see {@link #getResultTypeKey}).
	 */
	@Nullable
	private static JavaType getResultTypeForExecution(SwitchNode node, Context ctx) {
		List<Object> resultTypeKey = getResultTypeKey(node, ctx);
		if (!ResolutionCache.isClosed(resultTypeKey)) {
			return determineResultType(node, ctx);
		}
		Optional<JavaType> resultType = ctx.run.cache.get(node, resultTypeKey, () -> Optional.ofNullable(determineResultType(node, ctx)));
		return resultType.orElse(null);
	}

	@Nullable
	private static JavaType determineResultType(SwitchNode node, Context ctx) {
		Context typesCtx = ctx.typesOnly();
		Results results = new Results(ctx.getExpectation());
		try {
			analyseBodies(node, typesCtx, results);
			return getResultType(node, typesCtx, results);
		} catch (NodeException | Signals.UnresolvableUntilRuntime e) {
			// e.g. a member of a value whose declared type is Object under dynamic typing
			return null;
		}
	}

	/**
	 * Returns the key under which the type of the switch expression is cached. The key contains everything the type
	 * depends on: the expectation, the declared type of {@code this} and the declared types of the variables that
	 * the cases may read from outside. The latter can differ between two executions of a compiled text, e.g. under
	 * dynamic typing for {@code var x = o.m();} with a method {@code m} that is found in the runtime class of
	 * {@code o}, or for the parameters of a lambda that is analysed for several overloads. {@code ctx} must be the
	 * context in which the switch expression is evaluated, not that of its cases, so that the analysis and the
	 * execution use the same key.
	 */
	private static List<Object> getResultTypeKey(SwitchNode node, Context ctx) {
		Expectation expectation = ctx.getExpectation();
		Class<?>[] lambdaParameterTypes = expectation.getLambdaParameterTypes();
		List<Object> key = new ArrayList<>();
		key.add(RESULT_TYPE);
		key.add(expectation.getKind());
		key.add(expectation.getExpectedTypes());
		key.add(lambdaParameterTypes == null ? null : Arrays.asList(lambdaParameterTypes));
		key.add(ctx.getThisUnchecked().getDeclaredType());
		for (String name : getNamesInCases(node, ctx)) {
			Value variable = ctx.lookupVariable(name);
			key.add(variable == null ? null : variable.getDeclaredType());
		}
		return key;
	}

	/**
	 * Returns all names in the cases, including those of methods, fields and variables declared in the cases. Only
	 * the names of variables declared outside the switch matter, but more names only make the key longer.
	 */
	private static List<String> getNamesInCases(SwitchNode node, Context ctx) {
		return ctx.run.cache.get(node, NAMES_IN_CASES, () -> {
			Set<String> names = new LinkedHashSet<>();
			for (SwitchCaseNode switchCase : node.getCases()) {
				collectNames(switchCase, names);
			}
			return new ArrayList<>(names);
		});
	}

	private static void collectNames(Node node, Set<String> names) {
		if (node instanceof NameNode) {
			names.add(((NameNode) node).getName());
		}
		for (Node child : node.getChildren()) {
			collectNames(child, names);
		}
	}

	/**
	 * In Java, a case of a switch block may use a variable that is declared in a previous case, if it assigns it
	 * first (JLS 6.3, 16.2.9):
	 * <pre>
	 * switch (k) {
	 *     case 1: int x = 1; break;
	 *     case 2: x = 2; System.out.println(x);
	 * }
	 * </pre>
	 * If the execution starts at {@code case 2}, then the declaration of {@code x} is skipped. It is declared here
	 * with its type and the default value, which is never read because Java requires an assignment first.
	 */
	private static void declareSkippedVariables(Context bodyCtx, List<SwitchCaseNode> skippedCases) {
		for (SwitchCaseNode switchCase : skippedCases) {
			for (Node statement : switchCase.getStatements()) {
				if (statement instanceof LocalVariableDeclarationNode) {
					JavaHandlers.declareWithoutInitializer(bodyCtx, (LocalVariableDeclarationNode) statement);
				}
			}
		}
	}

	/*
	 * Labels
	 */

	/**
	 * Returns the key that the selector is compared with: the name of an enum constant, otherwise the value of the
	 * label converted to the type of the selector, or {@link Value#INDETERMINATE} if it is not known.
	 */
	private static Object evaluateLabel(Context ctx, Node label, Selector selector) {
		if (selector.kind == SelectorKind.ENUM) {
			return evaluateEnumLabel(ctx, label, selector.enumClass);
		}
		if (label instanceof LiteralNode && ((LiteralNode) label).getText().equals("null")) {
			throw ctx.error(label, "'case null' is not supported");
		}
		Value value = ctx.evaluateObject(label, Expectation.hint(selector.labelClass));
		Value converted;
		try {
			converted = Operators.convertForAssignment(ctx, label, value, JavaTypes.of(selector.labelClass));
		} catch (NodeException e) {
			Class<?> labelType = ctx.getEffectiveType(value).toClass();
			throw ctx.error(label, "A case label of type '" + JavaTypes.of(labelType).getName() + "' does not match the selector type '" + JavaTypes.of(selector.labelClass).getName() + "'");
		}
		return converted.getObject();
	}

	/**
	 * An enum constant as label: its name, qualified (Java 21) or not. The constant is not read: Java compares the
	 * constants without reading the fields, so access listeners are not called (see the concept).
	 */
	private static String evaluateEnumLabel(Context ctx, Node label, Class<?> enumClass) {
		if (ctx.isCompletionTarget(label) && (label instanceof NameNode || label instanceof ErrorNode)) {
			throw new Signals.CompletionFound(Completions.completeEnumConstants(ctx, label, enumClass));
		}
		NameNode name = null;
		if (label instanceof NameNode) {
			name = (NameNode) label;
		} else if (label instanceof FieldAccessNode) {
			FieldAccessNode fieldAccess = (FieldAccessNode) label;
			Value target = ctx.evaluate(fieldAccess.getTarget());
			if (target.getKind() == Value.Kind.TYPE && target.getDeclaredClass() == enumClass) {
				ctx.completeIfTarget(fieldAccess.getName(), target, Expectation.hint(enumClass));
				name = fieldAccess.getName();
			}
		}
		String enumName = JavaTypes.of(enumClass).getName();
		if (name == null) {
			ctx.evaluate(label);
			throw ctx.error(label, "A case label of an enum switch must be a constant of '" + enumName + "'");
		}
		String constantName = name.getName();
		GeneralizedField constant = getEnumConstants(ctx, enumClass).stream()
			.filter(field -> field.getName().equals(constantName))
			.findFirst()
			.orElseThrow(() -> ctx.error(label, "'" + constantName + "' is not a constant of '" + enumName + "'"));
		ctx.recordConstruct(name, Members.getConstruct(constant));
		return constantName;
	}

	static List<GeneralizedField> getEnumConstants(Context ctx, Class<?> enumClass) {
		return Members.getFields(ctx, enumClass, null, true, false).stream()
			.filter(GeneralizedField::isEnumConstant)
			.collect(Collectors.toList());
	}

	/**
	 * Evaluates a {@code yield} statement: ends the execution of the switch expression with the value, or adds the
	 * value to the results in an analysis
	 */
	static Value yieldStatement(YieldNode node, Context ctx) {
		Results target = ctx.getJumpTargets().yieldTarget;
		if (target == null) {
			throw ctx.error(node, "'yield' outside of a switch expression");
		}
		Value value = ctx.evaluateObject(node.getExpression(), target.expectation);
		if (ctx.isExecution()) {
			throw new Signals.YieldSignal(value);
		}
		target.add(node.getExpression(), value);
		return Value.VOID;
	}

	private static final class Selector
	{
		final SelectorKind	kind;

		/**
		 * The type labels are converted to: the primitive type for primitives and wrappers, else the selector type
		 */
		final Class<?>		labelClass;

		@Nullable
		final Class<?>		enumClass;

		Selector(SelectorKind kind, Class<?> labelClass, @Nullable Class<?> enumClass) {
			this.kind = kind;
			this.labelClass = labelClass;
			this.enumClass = enumClass;
		}
	}

	private Switches() {}
}
