package dd.kms.zenodot.v2.java.impl.interpreter;

import com.google.common.primitives.Primitives;
import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.ErrorNode;
import dd.kms.zenodot.v2.core.nodes.IncompleteOperatorNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.nodes.SequenceNode;
import dd.kms.zenodot.v2.core.operators.BinaryOperationNode;
import dd.kms.zenodot.v2.core.operators.NumericOperations;
import dd.kms.zenodot.v2.core.operators.UnaryOperationNode;
import dd.kms.zenodot.v2.core.parselets.ExpressionStatementNode;
import dd.kms.zenodot.v2.core.parselets.LiteralNode;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.core.parselets.ParenthesizedNode;
import dd.kms.zenodot.v2.java.api.eval.*;
import dd.kms.zenodot.v2.java.common.ReflectionUtils;
import dd.kms.zenodot.v2.java.impl.common.Conversions;
import dd.kms.zenodot.v2.java.syntax.JavaGrammar;
import dd.kms.zenodot.v2.java.syntax.nodes.*;
import dd.kms.zenodot.v2.java.types.GenericTypes;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;
import dd.kms.zenodot.v2.java.types.TypeInference;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.BiFunction;
import java.util.stream.Collectors;

/**
 * The node handlers of the Java language
 */
final class JavaHandlers
{
	static void register(ResolverConfiguration config) {
		// expressions
		config.handler(LiteralNode.class,				handler(JavaHandlers::literal));
		config.handler(NameNode.class,					handler(JavaHandlers::simpleName));
		config.handler(ThisNode.class,					handler(JavaHandlers::thisNode));
		config.handler(ParenthesizedNode.class,			handler(JavaHandlers::parenthesized));
		config.handler(FieldAccessNode.class,			handler(JavaHandlers::fieldAccess));
		config.handler(MethodCallNode.class,			handler(JavaHandlers::methodCall));
		config.handler(ArrayAccessNode.class,			handler(JavaHandlers::arrayAccess));
		config.handler(ClassLiteralNode.class,			handler(JavaHandlers::classLiteral));
		config.handler(NewObjectNode.class,				handler(JavaHandlers::newObject));
		config.handler(NewArrayNode.class,				handler(JavaHandlers::newArray));
		config.handler(ArrayInitializerNode.class,		handler(JavaHandlers::arrayInitializer));
		config.handler(CastNode.class,					handler(JavaHandlers::cast));
		config.handler(InstanceOfNode.class,			handler(JavaHandlers::instanceOf));
		config.handler(ConditionalNode.class,			handler(JavaHandlers::conditional));
		config.handler(UnaryOperationNode.class,		handler(JavaHandlers::unaryOperation));
		config.handler(BinaryOperationNode.class,		handler(JavaHandlers::binaryOperation));
		config.handler(LambdaNode.class,				handler(Lambdas::evaluate));
		config.handler(MethodReferenceNode.class,		handler(MethodReferences::evaluate));
		config.handler(ErrorNode.class,					handler(JavaHandlers::error));
		config.handler(IncompleteOperatorNode.class,	handler(JavaHandlers::incompleteOperator));

		// statements
		config.handler(SequenceNode.class,				handler((node, ctx) -> ScriptMethods.evaluateScript(ctx, node.getStatements())));
		config.handler(BlockNode.class,					handler((node, ctx) -> evaluateStatements(ctx.withNewScope(), node.getStatements())));
		config.handler(ExpressionStatementNode.class,	handler(JavaHandlers::expressionStatement));
		config.handler(EmptyStatementNode.class,		handler((node, ctx) -> Value.VOID));
		config.handler(LocalVariableDeclarationNode.class, handler(JavaHandlers::localVariableDeclaration));
		config.handler(IfNode.class,					handler(JavaHandlers::ifStatement));
		config.handler(WhileNode.class,					handler(JavaHandlers::whileStatement));
		config.handler(DoWhileNode.class,				handler(JavaHandlers::doWhileStatement));
		config.handler(ForNode.class,					handler(JavaHandlers::forStatement));
		config.handler(ForEachNode.class,				handler(JavaHandlers::forEachStatement));
		config.handler(BreakNode.class,					handler(JavaHandlers::breakStatement));
		config.handler(ContinueNode.class,				handler(JavaHandlers::continueStatement));
		config.handler(ReturnNode.class,				handler(JavaHandlers::returnStatement));
		config.handler(ThrowNode.class,					handler(JavaHandlers::throwStatement));
		config.handler(TryNode.class,					handler(JavaHandlers::tryStatement));
		config.handler(SynchronizedNode.class,			handler(JavaHandlers::synchronizedStatement));
		config.handler(SwitchNode.class,				handler(Switches::evaluate));
		config.handler(YieldNode.class,					handler(Switches::yieldStatement));
		config.handler(ImportNode.class,				handler(ImportDeclarations::evaluate));
		config.handler(MethodDeclarationNode.class,		handler(ScriptMethods::evaluateDeclaration));
		config.handler(UnsupportedDeclarationNode.class, handler(JavaHandlers::unsupportedDeclaration));

		// completion
		config.completionProvider(NameNode.class,		Completions::completeName);
		config.completionProvider(LiteralNode.class,	Completions::completeLiteral);
		config.completionProvider(ThisNode.class,		Completions::completeThis);
		config.completionProvider(ErrorNode.class,		Completions::completeError);
		config.completionProvider(IncompleteOperatorNode.class,	Completions::completeOperator);
	}

	private static <N extends Node> NodeHandler<N> handler(BiFunction<N, Context, Value> handler) {
		return (node, context) -> handler.apply(node, (Context) context);
	}

	/*
	 * Simple expressions
	 */
	private static Value literal(LiteralNode node, Context ctx) {
		ctx.completeIfTarget(node, null, ctx.getExpectation());
		Object value = node.getValue();
		if (value == null) {
			if (!node.getText().equals("null")) {
				// invalid literal: the parser has reported the error
				throw new Signals.SyntaxErrorReached(node);
			}
			return Value.of(null, JavaTypes.NULL_TYPE);
		}
		// literal values are known even if values are not evaluated
		return Value.of(value, JavaTypes.of(Primitives.unwrap(value.getClass())));
	}

	private static Value thisNode(ThisNode node, Context ctx) {
		ctx.completeIfTarget(node, null, ctx.getExpectation());
		return ctx.getThis();
	}

	private static Value parenthesized(ParenthesizedNode node, Context ctx) {
		return ctx.evaluateObject(node.getExpression(), ctx.getExpectation());
	}

	private static Value incompleteOperator(IncompleteOperatorNode node, Context ctx) {
		ctx.evaluate(node.getOperand());
		ctx.completeIfTarget(node, null, Expectation.NONE);
		throw new Signals.SyntaxErrorReached(node);
	}

	private static Value unsupportedDeclaration(UnsupportedDeclarationNode node, Context ctx) {
		// the parser has reported the declaration
		throw new Signals.SyntaxErrorReached(node);
	}

	private static Value error(ErrorNode node, Context ctx) {
		ctx.completeIfTarget(node, null, ctx.getExpectation());
		throw new Signals.SyntaxErrorReached(node);
	}

	/*
	 * Names and members
	 */

	/**
	 * Resolves a simple name as local or user variable, field of {@code this}, statically imported field, class or
	 * package (JLS 6.5.2)
	 */
	private static Value simpleName(NameNode node, Context ctx) {
		ctx.completeIfTarget(node, null, ctx.getExpectation());
		if (node.isEmpty()) {
			throw new Signals.SyntaxErrorReached(node);
		}
		String name = node.getName();
		ScriptMethods.checkVariableIsDeclared(ctx, node);
		Value variable = ctx.lookupVariable(name);
		if (variable != null) {
			return variable;
		}
		Value thisTarget = getThisTarget(ctx);
		if (thisTarget != null && Members.findField(ctx, thisTarget, name) != null) {
			return Members.accessField(ctx, node, node, thisTarget);
		}
		Value importedField = ImportDeclarations.accessImportedField(ctx, node);
		if (importedField != null) {
			return importedField;
		}
		Value typeOrPackage = Types.tryResolveNamePart(ctx, node, null);
		if (typeOrPackage != null) {
			return typeOrPackage;
		}
		throw ctx.error(node, "Cannot resolve symbol '" + name + "'");
	}

	/**
	 * Returns {@code this} as target for unqualified members. If {@code this} is {@code null}, only static members can be used. Before the
	 * execution, its type is returned then, so that only these are offered and accepted. During the execution, {@code toString()} fails
	 * with the same {@link NullPointerException} as {@code this.toString()}.
	 */
	@Nullable
	private static Value getThisTarget(Context ctx) {
		Value thisValue = ctx.getThis();
		if (thisValue.getDeclaredClass() == null) {
			return null;
		}
		return thisValue.getObjectOrIndeterminate() == null && !ctx.isExecution() ? Value.ofType(thisValue.getDeclaredType()) : thisValue;
	}

	private static Value evaluateQualifier(Context ctx, Node node) {
		Value value = ctx.evaluate(node);
		if (value.getKind() == Value.Kind.VOID) {
			throw ctx.error(node, "Cannot access members of an expression of type void");
		}
		return value;
	}

	private static Value fieldAccess(FieldAccessNode node, Context ctx) {
		Value qualifier = evaluateQualifier(ctx, node.getTarget());
		return accessMember(ctx, node, qualifier, node.getName(), Collections.emptyList(), null);
	}

	/**
	 * Accesses the field (or inner class or subpackage) {@code name} of {@code qualifier} if {@code arguments}
	 * is {@code null}, otherwise calls method {@code name} with the explicit {@code typeArguments}. Offers completions if {@code name} is the
	 * completion target.
	 */
	static Value accessMember(Context ctx, Node node, Value qualifier, NameNode name, List<JavaType> typeArguments, @Nullable List<Node> arguments) {
		ctx.completeIfTarget(name, qualifier, ctx.getExpectation());
		if (arguments != null && qualifier.getKind() == Value.Kind.PACKAGE) {
			throw ctx.error(name, "Cannot call a method on package '" + qualifier.getPackageName() + "'");
		}
		if (name.isEmpty()) {
			throw new Signals.SyntaxErrorReached(name);
		}
		if (arguments != null) {
			return Members.callMethod(ctx, node, name, qualifier, typeArguments, arguments);
		}
		switch (qualifier.getKind()) {
			case PACKAGE:
				return Types.resolveNamePart(ctx, name, qualifier);
			case TYPE: {
				if (Members.findField(ctx, qualifier, name.getName()) != null) {
					return Members.accessField(ctx, node, name, qualifier);
				}
				Value innerClass = Types.tryResolveNamePart(ctx, name, qualifier);
				if (innerClass != null) {
					return innerClass;
				}
				throw ctx.error(name, "Unknown field or inner class '" + name.getName() + "'");
			}
			default:
				return Members.accessField(ctx, node, name, qualifier);
		}
	}

	private static Value methodCall(MethodCallNode node, Context ctx) {
		NameNode name = node.getName();
		Value target;
		if (node.getTarget() == null) {
			ctx.completeIfTarget(name, null, ctx.getExpectation());
			if (ctx.run.scriptMethods.isDeclared(name.getName())) {
				// like in a nested class, the methods of the script hide all methods of "this" with that name (JLS 15.12.1)
				return Members.callScriptMethod(ctx, node, name, node.getArguments());
			}
			target = getThisTarget(ctx);
			if (!name.isEmpty() && !hasMethod(ctx, node, target, name.getName())) {
				// static imports are only searched if the class of "this" has no method with that name (JLS 15.12.1)
				List<Method> importedMethods = ImportDeclarations.findImportedMethods(ctx, name.getName());
				if (!importedMethods.isEmpty()) {
					return Members.callMethod(ctx, node, name, null, importedMethods, null, Collections.emptyList(), node.getArguments());
				}
			}
			if (target == null) {
				throw ctx.error(name, "Unknown method '" + name.getName() + "'");
			}
		} else {
			target = evaluateQualifier(ctx, node.getTarget());
			if (node.getTarget() instanceof ThisNode && ctx.run.scriptMethods.isDeclared(name.getName()) && !hasMethod(ctx, node, target, name.getName())) {
				throw ctx.error(name, "'this' has no method '" + name.getName() + "'. Call the method of the script without 'this'.");
			}
			return accessMember(ctx, node, target, name, Types.resolveTypeArguments(ctx, node.getTypeArguments()), node.getArguments());
		}
		if (name.isEmpty()) {
			throw new Signals.SyntaxErrorReached(name);
		}
		return Members.callMethod(ctx, node, name, target, Collections.emptyList(), node.getArguments());
	}

	/**
	 * Returns whether the class of the target has a method named {@code name}, regardless of its visibility
	 */
	private static boolean hasMethod(Context ctx, Node callNode, @Nullable Value target, String name) {
		Class<?> clazz = target == null ? null : Members.getTargetClass(ctx, target);
		return clazz != null && ctx.run.cache.get(callNode, Arrays.asList("has method", clazz, name), () -> !Members.getMethods(ctx, clazz, name, false, false).isEmpty());
	}

	private static Value classLiteral(ClassLiteralNode node, Context ctx) {
		JavaType type = Types.resolve(ctx, node.getType());
		ctx.completeIfTarget(node.getClassKeyword(), Value.ofType(type), ctx.getExpectation());
		Class<?> clazz = type.toClass();
		return Value.of(clazz, JavaTypes.parameterized(Class.class, Primitives.wrap(clazz)));
	}

	/*
	 * Arrays
	 */
	private static Value arrayAccess(ArrayAccessNode node, Context ctx) {
		Value array = ctx.evaluateObject(node.getArray());
		JavaType componentJavaType = ctx.getEffectiveType(array).getComponentType();
		if (componentJavaType == null) {
			throw ctx.typeError(node, "Cannot apply [] to non-array types", array);
		}
		ctx.checkIsInstanceOfDeclaredType(node.getArray(), array);
		Value index = evaluateIntExpression(ctx, node.getIndex());
		Class<?> componentType = ctx.getEffectiveType(array).toClass().getComponentType();
		Object arrayObject = array.getObjectOrIndeterminate();
		Object indexObject = index.getObjectOrIndeterminate();
		boolean executeSideEffects = ctx.isExecuteSideEffects();
		Value.Setter setter = value -> {
			if (executeSideEffects && value != Value.INDETERMINATE && arrayObject != Value.INDETERMINATE && indexObject != Value.INDETERMINATE) {
				setArrayElement(arrayObject, toInt(indexObject), Conversions.convert(value, componentType));
			}
		};
		if (arrayObject == Value.INDETERMINATE || indexObject == Value.INDETERMINATE || !ctx.isEvaluateValues() || ctx.isWriteOnly()) {
			return Value.of(Value.INDETERMINATE, componentJavaType, setter);
		}
		try {
			int i = toInt(indexObject);
			checkIndex(arrayObject, i);
			return Value.of(Array.get(arrayObject, i), componentJavaType, setter);
		} catch (RuntimeException e) {
			if (ctx.isExecution()) {
				throw new Signals.ScriptException(node, e);
			}
			// e.g. an invalid index; it is up to the execution whether this access takes place at all
			return Value.of(Value.INDETERMINATE, componentJavaType, setter);
		}
	}

	/**
	 * The exceptions of {@link Array} have no message or another class than those of an array access in Java
	 */
	private static void setArrayElement(Object array, int index, @Nullable Object value) {
		checkIndex(array, index);
		Class<?> componentType = array.getClass().getComponentType();
		if (value != null && !componentType.isPrimitive() && !componentType.isInstance(value)) {
			throw new ArrayStoreException(value.getClass().getName());
		}
		Array.set(array, index, value);
	}

	private static void checkIndex(@Nullable Object array, int index) {
		if (array == null) {
			throw new NullPointerException("Cannot access an element of null");
		}
		int length = Array.getLength(array);
		if (index < 0 || index >= length) {
			throw new ArrayIndexOutOfBoundsException("Index " + index + " out of bounds for length " + length);
		}
	}

	private static int toInt(@Nullable Object value) {
		return (Integer) Conversions.convert(value, int.class);
	}

	private static Value evaluateIntExpression(Context ctx, Node node) {
		Value value = ctx.evaluateObject(node, Expectation.hint(int.class));
		Class<?> type = NumericOperations.unbox(ctx.getEffectiveType(value).toClass());
		if (type != int.class && type != short.class && type != char.class && type != byte.class) {
			throw ctx.typeError(node, "Expected an expression of type int, but found '" + JavaTypes.of(ctx.getEffectiveType(value).toClass()).getName() + "'", value);
		}
		return value;
	}

	private static Value newArray(NewArrayNode node, Context ctx) {
		JavaType elementType = Types.resolve(ctx, node.getElementType());
		if (elementType.toClass() == void.class) {
			throw ctx.error(node.getElementType(), "Cannot create arrays of void");
		}
		List<Node> dimensionExpressions = node.getDimensionExpressions();
		// the number of dimensions includes those with dimension expressions
		JavaType arrayType = Types.getArrayType(elementType, node.getDimensions());
		if (node.getInitializer() != null) {
			return ctx.evaluateObject(node.getInitializer(), Expectation.of(arrayType));
		}
		List<Object> dimensionObjects = new ArrayList<>();
		for (Node dimensionExpression : dimensionExpressions) {
			dimensionObjects.add(evaluateIntExpression(ctx, dimensionExpression).getObjectOrIndeterminate());
		}
		if (dimensionObjects.contains(Value.INDETERMINATE) || !ctx.isExecuteSideEffects()) {
			// an analysis must not allocate memory of a size the script chooses
			return Value.indeterminate(arrayType);
		}
		try {
			int[] dimensions = dimensionObjects.stream().mapToInt(JavaHandlers::toInt).toArray();
			Class<?> componentClass = Types.getArrayType(elementType, node.getDimensions() - dimensions.length).toClass();
			return Value.of(Array.newInstance(componentClass, dimensions), arrayType);
		} catch (RuntimeException | OutOfMemoryError e) {
			throw new Signals.ScriptException(node, e);
		}
	}

	private static Value arrayInitializer(ArrayInitializerNode node, Context ctx) {
		List<JavaType> expectedTypes = ctx.getExpectation().getExpectedTypes();
		JavaType arrayType = expectedTypes == null ? null : expectedTypes.stream().filter(type -> type.getComponentType() != null).findFirst().orElse(null);
		if (arrayType == null) {
			throw ctx.error(node, "An array initializer is only allowed where an array type is expected");
		}
		JavaType componentType = arrayType.getComponentType();
		List<Object> elements = new ArrayList<>();
		boolean known = ctx.isEvaluateValues();
		for (Node elementNode : node.getElements()) {
			Value element = ctx.evaluateObject(elementNode, Expectation.of(componentType));
			Value converted = Operators.convertForAssignment(ctx, elementNode, element, componentType);
			known &= !converted.isIndeterminate();
			elements.add(converted.getObjectOrIndeterminate());
		}
		if (!known) {
			return Value.indeterminate(arrayType);
		}
		Object array = Array.newInstance(arrayType.toClass().getComponentType(), elements.size());
		for (int i = 0; i < elements.size(); i++) {
			Array.set(array, i, elements.get(i));
		}
		return Value.of(array, arrayType);
	}

	/*
	 * Object creation, casts and type checks
	 */
	private static Value newObject(NewObjectNode node, Context ctx) {
		JavaType type = Types.resolveCreatedType(ctx, node.getType());
		if (node.getType().isDiamond()) {
			type = TypeInference.openTypeArguments(type.toClass());
		} else if (type.getTypeArguments().isEmpty()) {
			type = JavaTypes.withUnknownArguments(type.toClass());
		}
		return Members.callConstructor(ctx, node, node.getType(), type, node.getArguments());
	}

	private static Value cast(CastNode node, Context ctx) {
		JavaType targetType = Types.resolve(ctx, node.getType());
		Class<?> targetClass = targetType.toClass();
		Value operand = ctx.evaluateObject(node.getOperand(), Expectation.castTo(targetType));
		JavaType sourceType = ctx.getEffectiveType(operand);
		Class<?> sourceClass = sourceType.toClass();
		if (!Conversions.isCastable(sourceClass, targetClass) && !isUnboxingAndPrimitiveCast(sourceClass, targetClass)) {
			if (Conversions.isCastable(operand.getDeclaredClass(), targetClass)) {
				// valid Java, but the cast fails for this object
				return failedCast(ctx, node, sourceType, targetType);
			}
			throw ctx.typeError(node, "Cannot cast '" + sourceType.getName() + "' to '" + targetType.getName() + "'", operand);
		}
		if (operand.isIndeterminate()) {
			return Value.indeterminate(targetType);
		}
		try {
			// (int) o for an Object is a cast to Integer and unboxing, so a Long is no int
			Object converted = NumericOperations.unbox(sourceClass) != null
				? Conversions.cast(operand.getObject(), targetClass)
				: Conversions.convert(operand.getObject(), Primitives.wrap(targetClass));
			if (converted == null && targetClass.isPrimitive()) {
				throw new NullPointerException("Unboxing of null");
			}
			return Value.of(converted, targetType);
		} catch (RuntimeException e) {
			if (ctx.isExecution()) {
				throw new Signals.ScriptException(node, e);
			}
			return Value.indeterminate(targetType);
		}
	}

	/**
	 * Handles a cast or an assignment that is valid for the declared type of a value, but not for its runtime type. Like
	 * in Java, it throws a {@link ClassCastException} during the execution, which the script can catch.
	 */
	static Value failedCast(Context ctx, Node node, JavaType runtimeType, JavaType targetType) {
		if (ctx.isExecution()) {
			String message = "Cannot cast '" + runtimeType.getName() + "' to '" + targetType.getName() + "'";
			throw new Signals.ScriptException(node, new ClassCastException(message));
		}
		return Value.indeterminate(targetType);
	}

	/**
	 * Zenodot 1 accepted casts like {@code (int) doubleObject} (unboxing followed by a narrowing primitive
	 * conversion), which Java rejects. They are kept for compatibility.
	 */
	private static boolean isUnboxingAndPrimitiveCast(@Nullable Class<?> source, Class<?> target) {
		if (source == null || source.isPrimitive() || !target.isPrimitive()) {
			return false;
		}
		Class<?> unboxedSource = Primitives.unwrap(source);
		return unboxedSource.isPrimitive() && NumericOperations.isNumericType(unboxedSource) && NumericOperations.isNumericType(target);
	}

	private static Value instanceOf(InstanceOfNode node, Context ctx) {
		Value operand = ctx.evaluateObject(node.getOperand());
		JavaType targetType = Types.resolve(ctx, node.getType());
		Class<?> targetClass = targetType.toClass();
		Class<?> sourceClass = ctx.getEffectiveType(operand).toClass();
		if (targetClass.isPrimitive() || sourceClass != null && sourceClass.isPrimitive()) {
			throw ctx.error(node, "Inconvertible types: '" + JavaTypes.of(sourceClass).getName() + "' cannot be checked against '" + JavaTypes.of(targetClass).getName() + "'");
		}
		JavaType booleanType = JavaTypes.of(boolean.class);
		boolean matches = !operand.isIndeterminate() && targetClass.isInstance(operand.getObject());
		if (node.getVariable() != null) {
			ctx.createPatternVariable(node, targetType, matches ? operand.getObject() : Value.INDETERMINATE);
		}
		return operand.isIndeterminate() ? Value.indeterminate(booleanType) : Value.of(matches, booleanType);
	}

	/*
	 * Conditions
	 */
	private static Value evaluateCondition(Context ctx, Node node) {
		Value value = ctx.evaluateObject(node, Expectation.hint(boolean.class));
		Class<?> type = ctx.getEffectiveType(value).toClass();
		if (type == null || Primitives.unwrap(type) != boolean.class) {
			throw ctx.typeError(node, "Expected a boolean expression, but found '" + JavaTypes.of(type).getName() + "'", value);
		}
		ctx.checkIsInstanceOfDeclaredType(node, value);
		return value;
	}

	/**
	 * Returns the value of a condition, or {@code null} if it is not known
	 */
	@Nullable
	private static Boolean getKnownCondition(Context ctx, Node node, Value condition) {
		if (!ctx.isEvaluateValues()) {
			return null;
		}
		Object object = condition.getObjectOrIndeterminate();
		if (object == null) {
			if (ctx.isExecution()) {
				throw new Signals.ScriptException(node, new NullPointerException("Condition is null"));
			}
			return null;
		}
		return object instanceof Boolean ? (Boolean) object : null;
	}

	/**
	 * Evaluates a loop condition in an execution run
	 */
	private static boolean isTrue(Context ctx, Node condition) {
		Boolean value = getKnownCondition(ctx, condition, evaluateCondition(ctx, condition));
		return value != null && value;
	}

	private static Value conditional(ConditionalNode node, Context ctx) {
		Value condition = evaluateCondition(ctx, node.getCondition());
		Boolean knownCondition = getKnownCondition(ctx, node.getCondition(), condition);
		Context thenCtx = ctx.withPatternVariables(node.getCondition(), true);
		Context elseCtx = ctx.withPatternVariables(node.getCondition(), false);
		Expectation expectation = getOperandExpectation(node, thenCtx, elseCtx);
		Value thenValue;
		Value elseValue;
		if (knownCondition == null) {
			thenValue = thenCtx.evaluateObject(node.getThenExpression(), expectation);
			elseValue = elseCtx.evaluateObject(node.getElseExpression(), expectation);
		} else if (knownCondition) {
			thenValue = thenCtx.evaluateObject(node.getThenExpression(), expectation);
			elseValue = elseCtx.skipped().evaluateObject(node.getElseExpression(), expectation);
		} else {
			thenValue = thenCtx.skipped().evaluateObject(node.getThenExpression(), expectation);
			elseValue = elseCtx.evaluateObject(node.getElseExpression(), expectation);
		}
		JavaType resultType = getResultType(ctx, Arrays.asList(node.getThenExpression(), node.getElseExpression()), Arrays.asList(thenValue, elseValue));
		if (TypeInference.isOpen(thenValue.getDeclaredType()) || TypeInference.isOpen(elseValue.getDeclaredType())) {
			resultType = TypeInference.join(Arrays.asList(thenValue.getDeclaredType(), elseValue.getDeclaredType()));
		}
		if (knownCondition == null) {
			return Value.indeterminate(resultType);
		}
		return convertResult(ctx, node, knownCondition ? thenValue : elseValue, resultType);
	}

	/**
	 * Converts the result of a conditional or a switch expression to its type. If that is primitive, a result of
	 * {@code null} is an error, e.g. in {@code Integer i = b ? map.get("a") : 0;}, whose type is {@code int}.
	 */
	static Value convertResult(Context ctx, Node node, Value result, JavaType type) {
		if (result.isIndeterminate()) {
			return Value.indeterminate(type);
		}
		Object object = result.getObject();
		Class<?> clazz = type.toClass();
		if (clazz == null || !Primitives.unwrap(clazz).isPrimitive()) {
			return Value.of(object, type);
		}
		try {
			// a primitive result is a constant if its type is wider, e.g. in 'Byte b = switch (i) { default -> 1; };'
			return Value.of(result.getDeclaredType().isPrimitive() ? Conversions.cast(object, Primitives.unwrap(clazz)) : Conversions.convert(object, clazz), type);
		} catch (RuntimeException e) {
			if (ctx.isExecution()) {
				throw new Signals.ScriptException(node, e);
			}
			return Value.indeterminate(type);
		}
	}

	/**
	 * Java passes the target type of a conditional on to its operands, but not for a numeric conditional (JLS 15.25),
	 * i.e. if both operands have numeric types: {@code Object o = b ? switch (1) { case 1 -> 1; default -> 2L; } : 3;}
	 * yields the {@code Long 1}, because the switch expression gets no target type and is a {@code long}. The target
	 * type only makes a difference for a switch expression, so the types of the operands are only determined
	 * beforehand if one of them is a switch expression. A lambda or method reference makes the conditional
	 * non-numeric anyway.
	 */
	private static Expectation getOperandExpectation(ConditionalNode node, Context thenCtx, Context elseCtx) {
		Expectation expectation = thenCtx.getExpectation();
		if (expectation.getKind() != Expectation.Kind.ASSIGNMENT_OR_INVOCATION
			|| !isSwitchExpression(node.getThenExpression()) && !isSwitchExpression(node.getElseExpression())) {
			return expectation;
		}
		try {
			Class<?> thenType = getStaticType(thenCtx, node.getThenExpression(), expectation.asHint());
			Class<?> elseType = getStaticType(elseCtx, node.getElseExpression(), expectation.asHint());
			boolean numeric = thenType != null && elseType != null
				&& NumericOperations.isNumericType(Primitives.unwrap(thenType)) && NumericOperations.isNumericType(Primitives.unwrap(elseType));
			return numeric ? expectation.asHint() : expectation;
		} catch (NodeException | Signals.UnresolvableUntilRuntime e) {
			// the evaluation of the operands reports the error
			return expectation;
		}
	}

	@Nullable
	private static Class<?> getStaticType(Context ctx, Node node, Expectation expectation) {
		Context typesCtx = ctx.typesOnly();
		return typesCtx.getEffectiveType(typesCtx.evaluateObject(node, expectation)).toClass();
	}

	private static boolean isSwitchExpression(Node node) {
		while (node instanceof ParenthesizedNode) {
			node = ((ParenthesizedNode) node).getExpression();
		}
		return node instanceof SwitchNode;
	}

	/**
	 * Returns the type of a conditional or a switch expression that is determined by its possible results (JLS 15.25,
	 * 15.28.1)
	 */
	static JavaType getResultType(Context ctx, List<Node> nodes, List<Value> results) {
		List<JavaType> types = results.stream().map(ctx::getEffectiveType).collect(Collectors.toList());
		if (types.stream().distinct().count() > 1 && types.stream().allMatch(type -> NumericOperations.isNumericType(type.toClass()))) {
			return JavaTypes.of(getNumericResultType(ctx, nodes, types));
		}
		return types.stream().reduce(JavaHandlers::getCommonType).orElse(JavaTypes.NULL_TYPE);
	}

	/**
	 * Numeric results have the smallest type among {@code byte}, {@code short} and {@code char} that all of them have or can
	 * be converted to, where {@code int} constants count as well if they fit. Otherwise, numeric promotion applies:
	 * {@code b ? 'x' : 0} is a {@code char}, but {@code b ? 'x' : i} an {@code int}.
	 */
	private static Class<?> getNumericResultType(Context ctx, List<Node> nodes, List<JavaType> types) {
		List<Class<?>> classes = types.stream().map(type -> Primitives.unwrap(type.toClass())).collect(Collectors.toList());
		for (Class<?> candidate : Arrays.asList(byte.class, short.class, char.class)) {
			if (!classes.contains(candidate)) {
				continue;
			}
			boolean accepted = true;
			for (int i = 0; i < nodes.size() && accepted; i++) {
				accepted = Conversions.isIdentityOrWidening(classes.get(i), candidate)
					|| types.get(i).toClass() == int.class && Constants.isNarrowable(Constants.getValue(ctx, nodes.get(i)), int.class, candidate);
			}
			if (accepted) {
				return candidate;
			}
		}
		return classes.stream().reduce((type1, type2) -> type1 == type2 ? type1 : NumericOperations.binaryPromotion(type1, type2)).get();
	}

	/**
	 * Returns the common type of two results that are not both numeric. If the types have different type arguments, then
	 * those of the result are unknown.
	 */
	private static JavaType getCommonType(JavaType thenType, JavaType elseType) {
		if (thenType.equals(elseType)) {
			return thenType;
		}
		if (thenType.isNullType() && !elseType.isPrimitive()) {
			return elseType;
		}
		if (elseType.isNullType() && !thenType.isPrimitive()) {
			return thenType;
		}
		Class<?> resultClass = getCommonClass(thenType.toClass(), elseType.toClass());
		if (resultClass == null || resultClass.getTypeParameters().length == 0) {
			return JavaTypes.of(resultClass);
		}
		JavaType thenResultType = GenericTypes.asSuper(thenType, resultClass);
		return thenResultType.equals(GenericTypes.asSuper(elseType, resultClass)) ? thenResultType : JavaTypes.withUnknownArguments(resultClass);
	}

	@Nullable
	private static Class<?> getCommonClass(@Nullable Class<?> thenType, @Nullable Class<?> elseType) {
		if (thenType == elseType) {
			return thenType;
		}
		if (thenType == null) {
			return Primitives.wrap(elseType);
		}
		if (elseType == null) {
			return Primitives.wrap(thenType);
		}
		Class<?> unboxedThen = Primitives.unwrap(thenType);
		Class<?> unboxedElse = Primitives.unwrap(elseType);
		if (unboxedThen == boolean.class && unboxedElse == boolean.class) {
			return boolean.class;
		}
		return ReflectionUtils.getCommonSuperClass(Primitives.wrap(thenType), Primitives.wrap(elseType));
	}

	/*
	 * Operators
	 */
	private static Value unaryOperation(UnaryOperationNode node, Context ctx) {
		String operator = node.getOperator();
		if (!operator.equals("++") && !operator.equals("--")) {
			// the operand has no target type in Java, e.g. 'Object o = -switch …' negates a standalone switch expression
			Value operand = ctx.evaluateObject(node.getOperand(), ctx.getExpectation().asHint());
			return Operators.unary(ctx, node, operator, operand);
		}
		Value operand = ctx.evaluateObject(node.getOperand());
		Value.Setter setter = operand.getSetter();
		if (setter == null) {
			throw ctx.error(node, "Operator '" + operator + "' cannot be applied because the operand does not permit assignments");
		}
		Class<?> type = NumericOperations.unbox(ctx.getEffectiveType(operand).toClass());
		if (!NumericOperations.isNumericType(type)) {
			throw ctx.typeError(node, "Operator '" + operator + "' cannot be applied to '" + JavaTypes.of(operand.getDeclaredClass()).getName() + "'", operand);
		}
		Value one = Value.of(1, JavaTypes.of(int.class));
		Value result = Operators.binary(ctx, node, operator.equals("++") ? "+" : "-", operand, one);
		Value newValue = Operators.castBack(ctx, node, result, operand.getDeclaredType());
		assign(ctx, node, setter, newValue.getObjectOrIndeterminate());
		return node.isPostfix() ? operand.withoutSetter() : newValue.withoutSetter();
	}

	private static Value binaryOperation(BinaryOperationNode node, Context ctx) {
		String operator = node.getOperator();
		if (JavaGrammar.ASSIGNMENT_OPERATORS.contains(operator)) {
			return assignment(node, ctx);
		}
		if (operator.equals("&&") || operator.equals("||")) {
			return shortCircuitOperation(node, ctx);
		}
		Value left = ctx.evaluateObject(node.getLeft());
		Value right = ctx.evaluateObject(node.getRight());
		return Operators.binary(ctx, node, operator, left, right);
	}

	private static Value shortCircuitOperation(BinaryOperationNode node, Context ctx) {
		String operator = node.getOperator();
		boolean isAnd = operator.equals("&&");
		Value left = ctx.evaluateObject(node.getLeft(), Expectation.hint(boolean.class));
		// the type of the left operand is checked with the right one; until then, it may be no boolean
		Boolean knownLeft = !left.isIndeterminate() && ctx.isEvaluateValues() && left.getObject() instanceof Boolean ? (Boolean) left.getObject() : null;
		if (ctx.isExecution() && left.getObject() == null && NumericOperations.unbox(ctx.getEffectiveType(left).toClass()) == boolean.class) {
			throw new Signals.ScriptException(node.getLeft(), new NullPointerException("Unboxing of null"));
		}
		Context rightCtx = ctx.withPatternVariables(node.getLeft(), isAnd);
		boolean shortCircuit = knownLeft != null && knownLeft != isAnd;
		JavaType booleanType = JavaTypes.of(boolean.class);
		if (shortCircuit) {
			if (!ctx.isExecution() || ctx.containsCompletionTarget(node.getRight())) {
				// check the skipped operand, e.g. for errors and code completion
				Value right = rightCtx.skipped().evaluateObject(node.getRight(), Expectation.hint(boolean.class));
				checkShortCircuitOperands(node, ctx, left, right);
			}
			return Value.of(knownLeft, booleanType);
		}
		Value right = rightCtx.evaluateObject(node.getRight(), Expectation.hint(boolean.class));
		checkShortCircuitOperands(node, ctx, left, right);
		if (knownLeft == null || right.isIndeterminate() || !ctx.isEvaluateValues()) {
			return Value.indeterminate(booleanType);
		}
		Object rightObject = right.getObject();
		if (rightObject == null) {
			if (!ctx.isExecution()) {
				return Value.indeterminate(booleanType);
			}
			throw new Signals.ScriptException(node.getRight(), new NullPointerException("Unboxing of null"));
		}
		return Value.of(rightObject, booleanType);
	}

	private static void checkShortCircuitOperands(BinaryOperationNode node, Context ctx, Value left, Value right) {
		try {
			Operators.getBinaryResultType(ctx, node, node.getOperator(), ctx.getEffectiveType(left).toClass(), ctx.getEffectiveType(right).toClass());
		} catch (NodeException e) {
			throw ctx.typeError(node, e.getMessage(), left, right);
		}
	}

	private static Value assignment(BinaryOperationNode node, Context ctx) {
		String operator = node.getOperator();
		Value left = operator.equals("=") ? ctx.evaluateAssignmentTarget(node.getLeft()) : ctx.evaluateObject(node.getLeft());
		Value.Setter setter = left.getSetter();
		if (setter == null) {
			throw ctx.error(node, "Operator '" + operator + "' cannot be applied because the left operand does not permit assignments");
		}
		Value newValue;
		if (operator.equals("=")) {
			Value right = ctx.evaluateObject(node.getRight(), Expectation.of(left.getDeclaredType()));
			newValue = Operators.convertForAssignment(ctx, node.getRight(), right, left.getDeclaredType());
		} else {
			Value right = ctx.evaluateObject(node.getRight());
			String binaryOperator = operator.substring(0, operator.length() - 1);
			Value result = Operators.binary(ctx, node, binaryOperator, left, right);
			Operators.checkCompoundAssignment(ctx, node, operator, left, result);
			newValue = Operators.castBack(ctx, node, result, left.getDeclaredType());
		}
		assign(ctx, node, setter, newValue.getObjectOrIndeterminate());
		return newValue.withoutSetter();
	}

	private static void assign(Context ctx, Node node, Value.Setter setter, @Nullable Object value) {
		try {
			setter.set(value);
		} catch (NodeException | Signals.ControlFlowSignal | Signals.ScriptException e) {
			throw e;
		} catch (Exception e) {
			if (ctx.isExecution()) {
				throw new Signals.ScriptException(node, e);
			}
			// the execution reports it if the assignment takes place
		}
	}

	/*
	 * Statements
	 */

	/**
	 * Evaluates statements. In analysis runs, a statement with an error is recorded and skipped, so errors in
	 * later statements are found as well.
	 */
	static Value evaluateStatements(Context ctx, List<Node> statements) {
		for (Node statement : statements) {
			if (!ctx.run.tolerant) {
				ctx.evaluate(statement);
				continue;
			}
			try {
				ctx.evaluate(statement);
			} catch (Signals.SyntaxErrorReached | Signals.UnresolvableUntilRuntime e) {
				// syntax errors have been reported by the parser
			} catch (NodeException e) {
				Interpreter.record(ctx.run, e);
			}
		}
		return Value.VOID;
	}

	private static Value expressionStatement(ExpressionStatementNode node, Context ctx) {
		ctx.evaluate(node.getExpression());
		return Value.VOID;
	}

	private static Value localVariableDeclaration(LocalVariableDeclarationNode node, Context ctx) {
		if (Types.isVar(ctx, node.getType())) {
			return varDeclaration(node, ctx);
		}
		JavaType type = Types.resolve(ctx, node.getType());
		if (type.toClass() == void.class) {
			throw ctx.error(node.getType(), "Variables cannot be of type void");
		}
		List<VariableDeclaratorNode> declarators = node.getDeclarators();
		for (int i = 0; i < declarators.size(); i++) {
			VariableDeclaratorNode declarator = declarators.get(i);
			JavaType variableType = Types.getArrayType(type, declarator.getAdditionalDimensions());
			Node initializer = declarator.getInitializer();
			if (initializer == null) {
				declareUnassigned(ctx, declarator, variableType, node.isFinal());
				continue;
			}
			Value value;
			try {
				Value initialValue = ctx.evaluateObject(initializer, Expectation.of(variableType));
				value = Operators.convertForAssignment(ctx, initializer, initialValue, variableType);
			} catch (NodeException | Signals.UnresolvableUntilRuntime e) {
				if (ctx.run.tolerant) {
					declareAfterFailedInitializer(ctx, node, type, declarators.subList(i, declarators.size()));
				}
				throw e;
			}
			declareInitialized(ctx, node, declarator, value);
		}
		return Value.VOID;
	}

	/**
	 * Java requires an assignment before the first read, so the default value is never read
	 */
	private static void declareUnassigned(Context ctx, VariableDeclaratorNode declarator, JavaType type, boolean isFinal) {
		Object defaultValue = type.isPrimitive() ? Array.get(Array.newInstance(type.toClass(), 1), 0) : null;
		ctx.declareUnassignedVariable(declarator.getName(), declarator.getName().getName(), Value.of(defaultValue, type), isFinal);
	}

	/**
	 * Declares the variables of a declaration whose execution has been skipped, with their default values. A
	 * {@code var} variable gets the type of its initializer, which is analysed types-only.
	 */
	static void declareWithoutInitializer(Context ctx, LocalVariableDeclarationNode node) {
		if (Types.isVar(ctx, node.getType())) {
			VariableDeclaratorNode declarator = node.getDeclarators().get(0);
			JavaType type = ctx.typesOnly().evaluateObject(declarator.getInitializer()).getDeclaredType();
			declareUnassigned(ctx, declarator, type, node.isFinal());
			return;
		}
		JavaType type = Types.resolve(ctx, node.getType());
		for (VariableDeclaratorNode declarator : node.getDeclarators()) {
			JavaType variableType = Types.getArrayType(type, declarator.getAdditionalDimensions());
			declareUnassigned(ctx, declarator, variableType, node.isFinal());
		}
	}

	/**
	 * The variable gets the declared type of the initializer with its type arguments. If the initializer fails in an
	 * analysis run, the variable is not declared, because its type is unknown.
	 */
	private static Value varDeclaration(LocalVariableDeclarationNode node, Context ctx) {
		List<VariableDeclaratorNode> declarators = node.getDeclarators();
		if (declarators.size() > 1) {
			throw ctx.error(declarators.get(1), "'var' is not allowed in a declaration of several variables");
		}
		VariableDeclaratorNode declarator = declarators.get(0);
		if (declarator.getAdditionalDimensions() > 0) {
			throw ctx.error(declarator, "'var' is not allowed with array brackets");
		}
		Node initializer = declarator.getInitializer();
		if (initializer == null) {
			throw ctx.error(declarator, "Cannot infer the type of 'var' without an initializer");
		}
		Node expression = initializer;
		while (expression instanceof ParenthesizedNode) {
			expression = ((ParenthesizedNode) expression).getExpression();
		}
		if (expression instanceof ArrayInitializerNode) {
			throw ctx.error(initializer, "Cannot infer the type of 'var' from an array initializer");
		}
		if (expression instanceof LambdaNode) {
			throw ctx.error(initializer, "Cannot infer the type of 'var' from a lambda");
		}
		if (expression instanceof MethodReferenceNode) {
			throw ctx.error(initializer, "Cannot infer the type of 'var' from a method reference");
		}
		Value value = ctx.evaluateObject(initializer);
		if (value.getDeclaredType().toClass() == null) {
			throw ctx.error(initializer, "Cannot infer the type of 'var' from null");
		}
		declareInitialized(ctx, node, declarator, value);
		return Value.VOID;
	}

	private static void declareInitialized(Context ctx, LocalVariableDeclarationNode node, VariableDeclaratorNode declarator, Value value) {
		Object constant = node.isFinal() ? Constants.getVariableValue(ctx, value.getDeclaredType(), declarator.getInitializer()) : null;
		ctx.declareVariable(declarator.getName(), declarator.getName().getName(), value, node.isFinal(), constant);
	}

	/**
	 * In analysis runs, the statement is skipped after the error. Declaring its remaining variables with their
	 * declared types (like javac does) avoids follow-up errors at their uses.
	 */
	private static void declareAfterFailedInitializer(Context ctx, LocalVariableDeclarationNode node, JavaType type, List<VariableDeclaratorNode> declarators) {
		for (VariableDeclaratorNode declarator : declarators) {
			JavaType variableType = Types.getArrayType(type, declarator.getAdditionalDimensions());
			try {
				ctx.declareVariable(declarator.getName(), declarator.getName().getName(), Value.indeterminate(variableType), node.isFinal());
			} catch (NodeException e) {
				// the variable is already defined; that error is not reported because the statement is skipped
			}
		}
	}

	private static Value ifStatement(IfNode node, Context ctx) {
		Value condition = evaluateCondition(ctx, node.getCondition());
		Boolean knownCondition = getKnownCondition(ctx, node.getCondition(), condition);
		Node thenStatement = node.getThenStatement();
		Node elseStatement = node.getElseStatement();
		Context thenCtx = ctx.withPatternVariables(node.getCondition(), true);
		Context elseCtx = ctx.withPatternVariables(node.getCondition(), false);
		if (ctx.isExecution() && knownCondition != null) {
			Node chosen = knownCondition ? thenStatement : elseStatement;
			Node other = knownCondition ? elseStatement : thenStatement;
			if (chosen != null) {
				(knownCondition ? thenCtx : elseCtx).withNewScope().evaluate(chosen);
			}
			analyseIfContainsCompletionTarget(knownCondition ? elseCtx : thenCtx, other);
			declarePatternVariablesAfterIf(ctx, node);
			return Value.VOID;
		}
		// analysis: a branch that is known to be taken is analysed normally, other branches types-only
		evaluateBranch(thenCtx, thenStatement, knownCondition != null && knownCondition);
		if (elseStatement != null) {
			evaluateBranch(elseCtx, elseStatement, knownCondition != null && !knownCondition);
		}
		declarePatternVariablesAfterIf(ctx, node);
		return Value.VOID;
	}

	/**
	 * If the execution can only continue after one of the branches, then the value of the condition is known there
	 */
	private static void declarePatternVariablesAfterIf(Context ctx, IfNode node) {
		Node condition = node.getCondition();
		if (PatternVariables.getMatchingPatterns(condition, true).isEmpty() && PatternVariables.getMatchingPatterns(condition, false).isEmpty()) {
			return;
		}
		boolean continuesAfterThen = StatementNode.canCompleteNormally(node.getThenStatement());
		boolean continuesAfterElse = node.getElseStatement() == null || StatementNode.canCompleteNormally(node.getElseStatement());
		if (continuesAfterThen != continuesAfterElse) {
			ctx.declarePatternVariables(condition, continuesAfterThen);
		}
	}

	/**
	 * After a loop without {@code break}, its condition is false
	 */
	private static void declarePatternVariablesAfterLoop(Context ctx, @Nullable Node condition, Node body) {
		if (condition != null && !PatternVariables.getMatchingPatterns(condition, false).isEmpty() && !Jumps.containsBreak(body)) {
			ctx.declarePatternVariables(condition, false);
		}
	}

	private static void evaluateBranch(Context ctx, Node branch, boolean taken) {
		Context branchCtx = ctx.withNewScope();
		(taken ? branchCtx : branchCtx.typesOnly()).evaluate(branch);
	}

	private static void analyseIfContainsCompletionTarget(Context ctx, @Nullable Node node) {
		if (node != null && ctx.containsCompletionTarget(node)) {
			ctx.withNewScope().typesOnly().evaluate(node);
		}
	}

	private static Value whileStatement(WhileNode node, Context ctx) {
		if (!ctx.isExecution()) {
			Context loopCtx = ctx.withNewScope().typesOnly();
			evaluateCondition(loopCtx, node.getCondition());
			inLoop(loopCtx.withPatternVariables(node.getCondition(), true)).evaluate(node.getBody());
			declarePatternVariablesAfterLoop(ctx, node.getCondition(), node.getBody());
			return Value.VOID;
		}
		while (isTrue(ctx, node.getCondition())) {
			if (!executeIteration(ctx.withPatternVariables(node.getCondition(), true), node.getBody())) {
				break;
			}
		}
		analyseIfContainsCompletionTarget(inLoop(ctx.withPatternVariables(node.getCondition(), true)), node.getBody());
		declarePatternVariablesAfterLoop(ctx, node.getCondition(), node.getBody());
		return Value.VOID;
	}

	private static Value doWhileStatement(DoWhileNode node, Context ctx) {
		if (!ctx.isExecution()) {
			Context loopCtx = ctx.withNewScope().typesOnly();
			inLoop(loopCtx).evaluate(node.getBody());
			evaluateCondition(loopCtx, node.getCondition());
			declarePatternVariablesAfterLoop(ctx, node.getCondition(), node.getBody());
			return Value.VOID;
		}
		do {
			if (!executeIteration(ctx, node.getBody())) {
				break;
			}
		} while (isTrue(ctx, node.getCondition()));
		declarePatternVariablesAfterLoop(ctx, node.getCondition(), node.getBody());
		return Value.VOID;
	}

	/**
	 * Returns a context for the body of a loop, which {@code break} and {@code continue} may leave
	 */
	private static Context inLoop(Context ctx) {
		return ctx.withJumpTargets(ctx.getJumpTargets().loopBody());
	}

	/**
	 * Executes the body of a loop. Returns false if the loop is left by {@code break}.
	 */
	private static boolean executeIteration(Context ctx, Node body) {
		try {
			inLoop(ctx.withNewScope()).evaluate(body);
			return true;
		} catch (Signals.BreakSignal e) {
			return false;
		} catch (Signals.ContinueSignal e) {
			return true;
		}
	}

	private static Value forStatement(ForNode node, Context ctx) {
		Context forCtx = ctx.withNewScope();
		for (Node initializer : node.getInitializers()) {
			forCtx.evaluate(initializer);
		}
		Node condition = node.getCondition();
		if (!ctx.isExecution()) {
			Context loopCtx = forCtx.typesOnly();
			if (condition != null) {
				evaluateCondition(loopCtx, condition);
				loopCtx = loopCtx.withPatternVariables(condition, true);
			}
			inLoop(loopCtx.withNewScope()).evaluate(node.getBody());
			for (Node update : node.getUpdates()) {
				loopCtx.evaluate(update);
			}
			declarePatternVariablesAfterLoop(ctx, condition, node.getBody());
			return Value.VOID;
		}
		while (condition == null || isTrue(forCtx, condition)) {
			Context iterationCtx = condition == null ? forCtx : forCtx.withPatternVariables(condition, true);
			if (!executeIteration(iterationCtx, node.getBody())) {
				break;
			}
			for (Node update : node.getUpdates()) {
				iterationCtx.evaluate(update);
			}
		}
		analyseIfContainsCompletionTarget(inLoop(condition == null ? forCtx : forCtx.withPatternVariables(condition, true)), node.getBody());
		declarePatternVariablesAfterLoop(ctx, condition, node.getBody());
		return Value.VOID;
	}

	/**
	 * Returns the type of the elements of an array or {@code Iterable}, or {@code null} if the type is neither of them
	 */
	@Nullable
	private static JavaType getElementType(JavaType type) {
		Class<?> clazz = type.toClass();
		return clazz != null && Iterable.class.isAssignableFrom(clazz) ? GenericTypes.getElementType(type) : type.getComponentType();
	}

	private static Value forEachStatement(ForEachNode node, Context ctx) {
		boolean isVar = Types.isVar(ctx, node.getType());
		JavaType declaredVariableType = isVar ? null : Types.resolve(ctx, node.getType());
		if (declaredVariableType != null && declaredVariableType.toClass() == void.class) {
			throw ctx.error(node.getType(), "Variables cannot be of type void");
		}
		Value iterable = ctx.evaluateObject(node.getIterable());
		JavaType iterableType = ctx.getEffectiveType(iterable);
		Class<?> iterableClass = iterableType.toClass();
		JavaType elementType = getElementType(iterableType);
		if (elementType == null) {
			throw ctx.typeError(node.getIterable(), "Expected an array or an Iterable, but found '" + iterableType.getName() + "'", iterable);
		}
		if (!isVar && !Conversions.isAssignable(elementType.toClass(), declaredVariableType.toClass())) {
			throw ctx.typeError(node.getType(), "Cannot assign elements of type '" + elementType.getName() + "' to '" + declaredVariableType.getName() + "'", iterable);
		}
		ctx.checkIsInstanceOfDeclaredType(node.getIterable(), iterable);
		JavaType variableType = declaredVariableType;
		if (isVar) {
			// the declared type of the iterable, not its runtime type, determines the type of the variable
			JavaType declaredElementType = getElementType(iterable.getDeclaredType());
			variableType = declaredElementType != null ? declaredElementType : JavaTypes.OBJECT;
		}
		Class<?> variableClass = variableType.toClass();
		String name = node.getName().getName();
		if (!iterableClass.isArray()) {
			Members.recordImplicitCall(ctx, node.getIterable(), iterableClass, "iterator");
		}
		if (!ctx.isExecution()) {
			Context loopCtx = ctx.withNewScope().typesOnly();
			loopCtx.declareVariable(node.getName(), name, Value.indeterminate(variableType), node.isFinal());
			inLoop(loopCtx).evaluate(node.getBody());
			return Value.VOID;
		}
		Object iterableObject = iterable.getObject();
		if (iterableObject == null) {
			throw new Signals.ScriptException(node.getIterable(), new NullPointerException("Cannot iterate over null"));
		}
		if (!iterableClass.isArray()) {
			// hasNext() and next() are not reported: whoever allows iterator() allows the iteration
			Members.beforeImplicitCall(ctx, node.getIterable(), iterableClass, "iterator", iterableObject);
		}
		Iterator<?> iterator = callJava(ctx, node, () -> iterableClass.isArray() ? arrayIterator(iterableObject) : Objects.requireNonNull(((Iterable<?>) iterableObject).iterator(), "The iterator is null"));
		while (callJava(ctx, node, iterator::hasNext)) {
			Object element = callJava(ctx, node, () -> Conversions.convert(iterator.next(), variableClass));
			Context iterationCtx = ctx.withNewScope();
			iterationCtx.declareVariable(node.getName(), name, Value.of(element, variableType), node.isFinal());
			if (!executeIteration(iterationCtx, node.getBody())) {
				break;
			}
		}
		if (ctx.containsCompletionTarget(node.getBody())) {
			Context loopCtx = ctx.withNewScope().typesOnly();
			loopCtx.declareVariable(node.getName(), name, Value.indeterminate(variableType), node.isFinal());
			inLoop(loopCtx).evaluate(node.getBody());
		}
		return Value.VOID;
	}

	private static Iterator<Object> arrayIterator(Object array) {
		int length = Array.getLength(array);
		return new Iterator<Object>() {
			private int index = 0;

			@Override
			public boolean hasNext() {
				return index < length;
			}

			@Override
			public Object next() {
				return Array.get(array, index++);
			}
		};
	}

	private static Value breakStatement(BreakNode node, Context ctx) {
		JumpTargets jumpTargets = ctx.getJumpTargets();
		if (!jumpTargets.breakAllowed) {
			throw ctx.error(node, jumpTargets.inSwitchExpression
				? "'break' cannot leave a switch expression; use 'yield' to provide its value"
				: "'break' outside of a loop or switch");
		}
		if (ctx.isExecution()) {
			throw new Signals.BreakSignal();
		}
		return Value.VOID;
	}

	private static Value continueStatement(ContinueNode node, Context ctx) {
		JumpTargets jumpTargets = ctx.getJumpTargets();
		if (!jumpTargets.continueAllowed) {
			throw ctx.error(node, jumpTargets.inSwitchExpression ? "'continue' cannot leave a switch expression" : "'continue' outside of a loop");
		}
		if (ctx.isExecution()) {
			throw new Signals.ContinueSignal();
		}
		return Value.VOID;
	}

	private static Value returnStatement(ReturnNode node, Context ctx) {
		JumpTargets jumpTargets = ctx.getJumpTargets();
		if (jumpTargets.inSwitchExpression) {
			throw ctx.error(node, "'return' cannot leave a switch expression; use 'yield' to provide its value");
		}
		if (jumpTargets.method != null) {
			checkReturnFromMethod(node, ctx, jumpTargets.method);
		}
		Value value = node.getExpression() == null ? Value.VOID : ctx.evaluateObject(node.getExpression(), jumpTargets.returnExpectation);
		if (value.getKind() == Value.Kind.OBJECT && jumpTargets.returnTypes != null) {
			jumpTargets.returnTypes.add(value.getDeclaredType());
		}
		List<JavaType> returnTypes = jumpTargets.returnExpectation.getExpectedTypes();
		if (node.getExpression() != null && returnTypes != null && !TypeInference.isOpenVariable(returnTypes.get(0))) {
			// a method or lambda has exactly one return type
			value = Operators.convertForAssignment(ctx, node.getExpression(), value, returnTypes.get(0));
		}
		if (ctx.isExecution()) {
			throw new Signals.ReturnSignal(value);
		}
		return Value.VOID;
	}

	private static void checkReturnFromMethod(ReturnNode node, Context ctx, ScriptMethod method) {
		boolean isVoid = method.getReturnType() == void.class;
		if (isVoid && node.getExpression() != null) {
			throw ctx.error(node.getExpression(), "Method '" + method.getName() + "' is void and cannot return a value");
		}
		if (!isVoid && node.getExpression() == null && ctx.run.caretPosition < 0) {
			// during code completion, the value may still be missing
			throw ctx.error(node, "Method '" + method.getName() + "' must return a value of type '" + method.getGenericReturnType().getName() + "'");
		}
	}

	private static Value throwStatement(ThrowNode node, Context ctx) {
		Value value = ctx.evaluateObject(node.getExpression(), Expectation.hint(Throwable.class));
		Class<?> type = ctx.getEffectiveType(value).toClass();
		if (type != null && !Throwable.class.isAssignableFrom(type)) {
			throw ctx.typeError(node.getExpression(), "Expected a Throwable, but found '" + JavaTypes.of(type).getName() + "'", value);
		}
		ctx.checkIsInstanceOfDeclaredType(node.getExpression(), value);
		if (ctx.isExecution()) {
			Object thrown = value.getObject();
			throw new Signals.ScriptException(node, thrown == null ? new NullPointerException("Cannot throw null") : (Throwable) thrown);
		}
		return Value.VOID;
	}

	/**
	 * Calls an iterator or closes a resource. Their code can throw anything and take any time.
	 */
	private static <T> T callJava(Context ctx, Node node, Callable<T> call) {
		try {
			return call.call();
		} catch (Throwable t) {
			throw Signals.fromJavaCode(node, t);
		} finally {
			ctx.guard.checkTimeout(ctx.run.text, node);
		}
	}

	/**
	 * The statement is reported like a node of an extension, because it affects threads of the host that need the same lock, and
	 * waiting for the lock cannot be interrupted.
	 */
	private static Value synchronizedStatement(SynchronizedNode node, Context ctx) {
		Value lock = ctx.evaluateObject(node.getLock());
		Class<?> type = ctx.getEffectiveType(lock).toClass();
		if (type == null || type.isPrimitive()) {
			throw ctx.typeError(node.getLock(), "Expected an object as lock, but found '" + JavaTypes.of(type).getName() + "'", lock);
		}
		ctx.recordConstruct(node, SynchronizedNode.class, AccessKind.CALL);
		if (!ctx.isExecution()) {
			ctx.evaluate(node.getBody());
			return Value.VOID;
		}
		Object lockObject = lock.getObject();
		if (lockObject == null) {
			throw new Signals.ScriptException(node.getLock(), new NullPointerException("Cannot synchronize on null"));
		}
		ctx.beforeAccess(node, SynchronizedNode.class, AccessKind.CALL, lockObject, new Object[0]);
		synchronized (lockObject) {
			ctx.evaluate(node.getBody());
		}
		return Value.VOID;
	}

	private static Value tryStatement(TryNode node, Context ctx) {
		if (!ctx.isExecution()) {
			analyseTryBody(ctx, node);
			for (CatchClauseNode catchClause : node.getCatchClauses()) {
				analyseCatchClause(ctx, catchClause);
			}
			if (node.getFinallyBlock() != null) {
				ctx.evaluate(node.getFinallyBlock());
			}
			return Value.VOID;
		}
		CatchClauseNode executedCatchClause = null;
		try {
			executeTryBody(ctx.withNewScope(), node, 0);
		} catch (Signals.ScriptException e) {
			Throwable thrown = e.getThrown();
			for (CatchClauseNode catchClause : node.getCatchClauses()) {
				Class<?> exceptionType = getCatchType(ctx, catchClause);
				boolean matches = catchClause.getTypes().stream().anyMatch(type -> Types.resolve(ctx, type).toClass().isInstance(thrown));
				if (matches) {
					executedCatchClause = catchClause;
					Context catchCtx = ctx.withNewScope();
					catchCtx.declareVariable(catchClause.getName(), catchClause.getName().getName(), Value.of(thrown, JavaTypes.of(exceptionType)), false);
					catchCtx.evaluate(catchClause.getBody());
					break;
				}
			}
			if (executedCatchClause == null) {
				throw e;
			}
		} finally {
			if (node.getFinallyBlock() != null) {
				ctx.evaluate(node.getFinallyBlock());
			}
		}
		for (CatchClauseNode catchClause : node.getCatchClauses()) {
			if (catchClause != executedCatchClause && ctx.containsCompletionTarget(catchClause)) {
				analyseCatchClause(ctx, catchClause);
			}
		}
		return Value.VOID;
	}

	private static void analyseTryBody(Context ctx, TryNode node) {
		Context bodyCtx = ctx.withNewScope();
		for (Node resourceNode : node.getResources()) {
			try {
				Value resource = evaluateResource(bodyCtx, resourceNode);
				Members.recordImplicitCall(bodyCtx, resourceNode, getResourceClass(bodyCtx, resourceNode, resource), "close");
			} catch (Signals.SyntaxErrorReached | Signals.UnresolvableUntilRuntime e) {
				// syntax errors have been reported by the parser
			} catch (NodeException e) {
				if (!ctx.run.tolerant) {
					throw e;
				}
				Interpreter.record(ctx.run, e);
			}
		}
		bodyCtx.evaluate(node.getBody());
	}

	/**
	 * Executes the body of a {@code try} statement with the resources from {@code index} on (JLS 14.20.3.1). They are closed in
	 * reverse order, before a {@code catch} clause or the {@code finally} block is executed.
	 */
	private static void executeTryBody(Context ctx, TryNode node, int index) {
		if (index == node.getResources().size()) {
			ctx.evaluate(node.getBody());
			return;
		}
		Node resourceNode = node.getResources().get(index);
		Value resource = evaluateResource(ctx, resourceNode);
		Class<?> resourceClass = getResourceClass(ctx, resourceNode, resource);
		Throwable thrown = null;
		try {
			executeTryBody(ctx, node, index + 1);
		} catch (Throwable t) {
			thrown = t;
			throw t;
		} finally {
			close(ctx, resourceNode, resource.getObject(), resourceClass, thrown);
		}
	}

	private static Value evaluateResource(Context ctx, Node resourceNode) {
		if (!(resourceNode instanceof LocalVariableDeclarationNode)) {
			return ctx.evaluateObject(resourceNode);
		}
		ctx.evaluate(resourceNode);
		return ctx.lookupVariable(((LocalVariableDeclarationNode) resourceNode).getDeclarators().get(0).getName().getName());
	}

	private static Class<?> getResourceClass(Context ctx, Node resourceNode, Value resource) {
		JavaType type = ctx.getEffectiveType(resource);
		Class<?> clazz = type.toClass();
		if (clazz == null || !AutoCloseable.class.isAssignableFrom(clazz)) {
			throw ctx.typeError(resourceNode, "Expected an AutoCloseable as resource, but found '" + type.getName() + "'", resource);
		}
		ctx.checkIsInstanceOfDeclaredType(resourceNode, resource);
		return clazz;
	}

	/**
	 * Closes a resource after the body has ended normally or with {@code thrown}. An exception of the script remains the one that
	 * is thrown, and that of {@code close()} is added to it. If the run has been stopped, then nothing is executed anymore, like in a
	 * {@code finally} block.
	 */
	private static void close(Context ctx, Node resourceNode, @Nullable Object resource, Class<?> resourceClass, @Nullable Throwable thrown) {
		if (resource == null) {
			return;
		}
		ctx.guard.step(ctx.run.text, resourceNode);
		Members.beforeImplicitCall(ctx, resourceNode, resourceClass, "close", resource);
		try {
			callJava(ctx, resourceNode, () -> {
				((AutoCloseable) resource).close();
				return null;
			});
		} catch (Signals.ScriptException e) {
			if (thrown instanceof Signals.CompletionFound) {
				return;
			}
			if (!(thrown instanceof Signals.ScriptException)) {
				throw e;
			}
			Throwable primary = ((Signals.ScriptException) thrown).getThrown();
			try {
				primary.addSuppressed(e.getThrown());
			} catch (IllegalArgumentException selfSuppression) {
				throw new Signals.ScriptException(resourceNode, selfSuppression);
			}
		}
	}

	private static void analyseCatchClause(Context ctx, CatchClauseNode catchClause) {
		Class<?> exceptionType = getCatchType(ctx, catchClause);
		Context catchCtx = ctx.withNewScope().typesOnly();
		catchCtx.declareVariable(catchClause.getName(), catchClause.getName().getName(), Value.indeterminate(JavaTypes.of(exceptionType)), false);
		catchCtx.evaluate(catchClause.getBody());
	}

	/**
	 * Returns the type of the exception variable: the caught type or, for multiple types, their common
	 * super class
	 */
	private static Class<?> getCatchType(Context ctx, CatchClauseNode catchClause) {
		Class<?> commonType = null;
		for (TypeNode typeNode : catchClause.getTypes()) {
			Class<?> type = Types.resolve(ctx, typeNode).toClass();
			if (!Throwable.class.isAssignableFrom(type)) {
				throw ctx.error(typeNode, "Expected a Throwable, but found '" + JavaTypes.of(type).getName() + "'");
			}
			commonType = commonType == null ? type : ReflectionUtils.getCommonSuperClass(commonType, type);
		}
		return commonType == null ? Throwable.class : commonType;
	}

	private JavaHandlers() {}
}
