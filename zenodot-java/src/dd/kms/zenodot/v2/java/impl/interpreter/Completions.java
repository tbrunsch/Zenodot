package dd.kms.zenodot.v2.java.impl.interpreter;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.ErrorNode;
import dd.kms.zenodot.v2.core.nodes.IncompleteOperatorNode;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.LiteralNode;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.java.api.completion.CallerContext;
import dd.kms.zenodot.v2.java.api.completion.CompletionInfo;
import dd.kms.zenodot.v2.java.api.completion.CompletionRequest;
import dd.kms.zenodot.v2.java.api.completion.StringLiteralCompletionProvider;
import dd.kms.zenodot.v2.java.api.eval.Expectation;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.api.matching.MatchRating;
import dd.kms.zenodot.v2.java.api.matching.StringMatch;
import dd.kms.zenodot.v2.java.api.matching.TypeMatch;
import dd.kms.zenodot.v2.java.api.result.CodeCompletion;
import dd.kms.zenodot.v2.java.common.GeneralizedExecutable;
import dd.kms.zenodot.v2.java.common.GeneralizedField;
import dd.kms.zenodot.v2.java.common.ReflectionUtils;
import dd.kms.zenodot.v2.java.impl.classes.ClassDataProvider;
import dd.kms.zenodot.v2.java.impl.classes.StaticImport;
import dd.kms.zenodot.v2.java.impl.common.JavaExecutable;
import dd.kms.zenodot.v2.java.impl.matching.MatchRatings;
import dd.kms.zenodot.v2.java.impl.result.codecompletions.CodeCompletionFactory;
import dd.kms.zenodot.v2.java.syntax.nodes.MethodReferenceNode;
import dd.kms.zenodot.v2.java.syntax.nodes.ThisNode;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;

import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;

/**
 * The completion providers of the Java language
 */
final class Completions
{
	private static final String		CLASS_KEYWORD	= "class";
	private static final String		ON_DEMAND		= "*";

	private static final Predicate<String>	ALL_NAMES	= name -> true;

	private static final Set<CompletionRequest.NameContext>	JAVA_NAME_CONTEXTS	= ImmutableSet.of(
		CompletionRequest.NameContext.EXPRESSION, CompletionRequest.NameContext.TYPE, CompletionRequest.NameContext.PACKAGE,
		CompletionRequest.NameContext.METHOD_REFERENCE, CompletionRequest.NameContext.IMPORT, CompletionRequest.NameContext.STATIC_IMPORT
	);

	/*
	 * Names
	 */
	static List<CodeCompletion> completeName(NameNode node, CompletionRequest request) {
		Context ctx = (Context) request.getContext();
		int begin = request.getInsertionBegin();
		int end = request.getInsertionEnd();
		String prefix = request.getTextToComplete();
		Value qualifier = request.getQualifier();
		boolean typeContext = request.getNameContext() == CompletionRequest.NameContext.TYPE;
		Expectation expectation = request.getExpectation();

		List<CodeCompletion> completions = new ArrayList<>();
		if (!JAVA_NAME_CONTEXTS.contains(request.getNameContext())) {
			// a name context of an extension, which completes such names itself
			return completions;
		}
		if (request.getNameContext() == CompletionRequest.NameContext.PACKAGE) {
			String packagePrefix = qualifier == null ? prefix : qualifier.getPackageName() + "." + prefix;
			return ClassDataProvider.completePackage(begin, end, packagePrefix);
		}
		if (request.getNameContext() == CompletionRequest.NameContext.METHOD_REFERENCE) {
			return completeMethodReference(ctx, node, qualifier, prefix, begin, end, expectation);
		}
		if (request.getNameContext() == CompletionRequest.NameContext.IMPORT || request.getNameContext() == CompletionRequest.NameContext.STATIC_IMPORT) {
			return completeImportName(ctx, qualifier, request.getNameContext() == CompletionRequest.NameContext.STATIC_IMPORT, prefix, begin, end);
		}
		if (qualifier == null) {
			if (!typeContext) {
				completions.addAll(completeKeywords(ctx, prefix, begin, end, expectation));
				completions.addAll(completeVariables(ctx, prefix, begin, end, expectation));
				completions.addAll(completeScriptMethods(ctx, prefix, begin, end, expectation));
				Predicate<String> notHidden = name -> !ctx.run.scriptMethods.isDeclared(name);
				Value thisValue = ctx.getThis();
				JavaType thisType = ctx.getEffectiveType(thisValue);
				Class<?> thisClass = thisType.toClass();
				if (thisClass != null) {
					completions.addAll(completeFields(ctx, thisValue, thisClass, false, prefix, begin, end, expectation, ALL_NAMES));
					completions.addAll(completeMethods(ctx, thisType, false, prefix, begin, end, expectation, notHidden));
				}
				for (StaticImport staticImport : ctx.run.classDataProvider.getStaticImports()) {
					Class<?> clazz = staticImport.getImportingClass();
					JavaType type = JavaTypes.of(clazz);
					completions.addAll(completeFields(ctx, Value.ofType(type), clazz, true, prefix, begin, end, expectation, staticImport::imports));
					completions.addAll(completeMethods(ctx, type, true, prefix, begin, end, expectation, notHidden.and(staticImport::imports)));
				}
			}
			completions.addAll(ctx.run.classDataProvider.completeClassName(begin, end, prefix, ctx.getSettings().isConsiderAllClassesForClassCompletions()));
			completions.addAll(ClassDataProvider.completePackage(begin, end, prefix));
			return completions;
		}
		switch (qualifier.getKind()) {
			case PACKAGE: {
				String packageName = qualifier.getPackageName();
				completions.addAll(ClassDataProvider.completeClassesInPackage(begin, end, packageName, prefix));
				completions.addAll(ClassDataProvider.completePackage(begin, end, packageName + "." + prefix));
				return completions;
			}
			case TYPE: {
				Class<?> clazz = qualifier.getDeclaredClass();
				if (clazz == null) {
					return completions;
				}
				if (!typeContext) {
					completions.addAll(completeFields(ctx, qualifier, clazz, true, prefix, begin, end, expectation, ALL_NAMES));
					completions.addAll(completeMethods(ctx, qualifier.getDeclaredType(), true, prefix, begin, end, expectation, ALL_NAMES));
				}
				completions.addAll(ClassDataProvider.completeInnerClass(prefix, clazz, begin, end));
				if (!typeContext && CLASS_KEYWORD.startsWith(prefix)) {
					MatchRating rating = MatchRatings.create(rateKeyword(CLASS_KEYWORD, prefix), TypeMatch.NONE, false);
					completions.add(CodeCompletionFactory.keywordCompletion(CLASS_KEYWORD, begin, end, rating));
				}
				return completions;
			}
			case OBJECT: {
				Class<?> clazz = ctx.getEffectiveType(qualifier).toClass();
				if (clazz == null) {
					// the literal null; for a value that happens to be null, the declared type counts
					throw ctx.error(node, "Cannot access members of null");
				}
				completions.addAll(completeFields(ctx, qualifier, clazz, false, prefix, begin, end, expectation, ALL_NAMES));
				completions.addAll(completeMethods(ctx, ctx.getEffectiveType(qualifier), false, prefix, begin, end, expectation, ALL_NAMES));
				return completions;
			}
			default:
				return completions;
		}
	}

	private static List<CodeCompletion> completeKeywords(Context ctx, String prefix, int begin, int end, Expectation expectation) {
		List<CodeCompletion> completions = new ArrayList<>();
		addKeywordCompletion(completions, "null", null, prefix, begin, end, expectation);
		addKeywordCompletion(completions, "false", boolean.class, prefix, begin, end, expectation);
		addKeywordCompletion(completions, "true", boolean.class, prefix, begin, end, expectation);
		addKeywordCompletion(completions, "this", ctx.getThisUnchecked().getDeclaredClass(), prefix, begin, end, expectation);
		return completions;
	}

	private static void addKeywordCompletion(List<CodeCompletion> completions, String keyword, @Nullable Class<?> type, String prefix, int begin, int end, Expectation expectation) {
		if (!keyword.startsWith(prefix)) {
			return;
		}
		MatchRating rating = MatchRatings.create(rateKeyword(keyword, prefix), expectation.rateTypeMatch(type), false);
		completions.add(CodeCompletionFactory.keywordCompletion(keyword, begin, end, rating));
	}

	/**
	 * If nothing has been typed yet, then every name matches equally well. Keywords are of less interest than names, so they
	 * come last.
	 */
	private static StringMatch rateKeyword(String keyword, String prefix) {
		return prefix.isEmpty() ? StringMatch.INVERSE_PREFIX : MatchRatings.rateStringMatch(prefix, keyword);
	}

	private static List<CodeCompletion> completeVariables(Context ctx, String prefix, int begin, int end, Expectation expectation) {
		List<CodeCompletion> completions = new ArrayList<>();
		Set<String> names = new TreeSet<>(ctx.scope.getNames());
		for (String name : names) {
			Value variable = ctx.lookupVariable(name);
			if (variable == null) {
				continue;
			}
			MatchRating rating = MatchRatings.create(MatchRatings.rateStringMatch(prefix, name), expectation.rateTypeMatch(variable.getDeclaredClass()), false);
			completions.add(CodeCompletionFactory.variableCompletion(name, begin, end, rating));
		}
		return completions;
	}

	private static List<CodeCompletion> completeScriptMethods(Context ctx, String prefix, int begin, int end, Expectation expectation) {
		List<CodeCompletion> completions = new ArrayList<>();
		for (ScriptMethod method : ctx.run.scriptMethods.getMethods()) {
			MatchRating rating = MatchRatings.create(MatchRatings.rateStringMatch(prefix, method.getName()), expectation.rateTypeMatch(method.getReturnType()), false);
			completions.add(CodeCompletionFactory.methodCompletion(method, begin, end, rating));
		}
		return completions;
	}

	private static List<CodeCompletion> completeFields(Context ctx, Value target, Class<?> clazz, boolean contextIsStatic, String prefix, int begin, int end, Expectation expectation, Predicate<String> nameFilter) {
		List<CodeCompletion> completions = new ArrayList<>();
		for (GeneralizedField field : Members.getFields(ctx, clazz, null, contextIsStatic, true)) {
			if (!nameFilter.test(field.getName())) {
				continue;
			}
			TypeMatch typeMatch;
			try {
				typeMatch = expectation.rateTypeMatch(getFieldValueType(ctx, field, target));
			} catch (Exception e) {
				// as in the old implementation, fields whose values cannot be determined are skipped
				continue;
			}
			boolean accessDiscouraged = Modifier.isStatic(field.getModifiers()) && !contextIsStatic;
			MatchRating rating = MatchRatings.create(MatchRatings.rateStringMatch(prefix, field.getName()), typeMatch, accessDiscouraged);
			completions.add(CodeCompletionFactory.fieldCompletion(field, begin, end, rating));
		}
		return completions;
	}

	/**
	 * Returns the runtime type of the field's value if runtime types are used and the value is known, else
	 * its declared type. A static field is not read, because that may run the static initializer of its class.
	 */
	@Nullable
	private static Class<?> getFieldValueType(Context ctx, GeneralizedField field, Value target) throws IllegalAccessException {
		Class<?> declaredType = Members.getFieldType(field, Members.getTargetType(ctx, target)).toClass();
		boolean isStatic = Modifier.isStatic(field.getModifiers());
		Object targetObject = isStatic ? null : target.getObjectOrIndeterminate();
		if (isStatic || !ctx.isEvaluateValues() || !ctx.isUseRuntimeTypes() || declaredType.isPrimitive() || targetObject == Value.INDETERMINATE || targetObject == null) {
			return declaredType;
		}
		ReflectionUtils.tryMakeAccessible(field);
		Object value = field.get(targetObject);
		return value == null ? declaredType : value.getClass();
	}

	private static List<CodeCompletion> completeMethods(Context ctx, JavaType type, boolean contextIsStatic, String prefix, int begin, int end, Expectation expectation, Predicate<String> nameFilter) {
		List<CodeCompletion> completions = new ArrayList<>();
		for (Method method : Members.getMethods(ctx, type.toClass(), null, contextIsStatic, true)) {
			if (!nameFilter.test(method.getName())) {
				continue;
			}
			boolean accessDiscouraged = Modifier.isStatic(method.getModifiers()) && !contextIsStatic;
			/*
			 * Even under dynamic typing only the declared return type is considered. Otherwise, the method
			 * would have to be invoked, possibly causing undesired side effects.
			 */
			JavaExecutable executable = JavaExecutable.of(method);
			Class<?> returnType = Executables.getReturnType(executable, type).toClass();
			MatchRating rating = MatchRatings.create(MatchRatings.rateStringMatch(prefix, method.getName()), expectation.rateTypeMatch(returnType), accessDiscouraged);
			completions.add(CodeCompletionFactory.methodCompletion(executable, begin, end, rating));
		}
		return completions;
	}

	/**
	 * Completes a part of the name in an import: packages first, then classes and member types, and after a class
	 * in a static import its static members. {@code *} is offered after a package (except in a static import) and
	 * after a class.
	 */
	private static List<CodeCompletion> completeImportName(Context ctx, @Nullable Value qualifier, boolean isStatic, String prefix, int begin, int end) {
		if (qualifier == null) {
			return ClassDataProvider.completePackage(begin, end, prefix);
		}
		List<CodeCompletion> completions = new ArrayList<>();
		switch (qualifier.getKind()) {
			case PACKAGE: {
				String packageName = qualifier.getPackageName();
				completions.addAll(ClassDataProvider.completeClassesInPackage(begin, end, packageName, prefix));
				completions.addAll(ClassDataProvider.completePackage(begin, end, packageName + "." + prefix));
				if (!isStatic) {
					addKeywordCompletion(completions, ON_DEMAND, null, prefix, begin, end, Expectation.NONE);
				}
				return completions;
			}
			case TYPE: {
				Class<?> clazz = qualifier.getDeclaredClass();
				if (clazz == null) {
					return completions;
				}
				if (isStatic) {
					completions.addAll(completeFields(ctx, qualifier, clazz, true, prefix, begin, end, Expectation.NONE, ALL_NAMES));
					completions.addAll(completeMethods(ctx, qualifier.getDeclaredType(), true, prefix, begin, end, Expectation.NONE, ALL_NAMES));
				}
				completions.addAll(ClassDataProvider.completeInnerClass(prefix, clazz, begin, end));
				addKeywordCompletion(completions, ON_DEMAND, null, prefix, begin, end, Expectation.NONE);
				return completions;
			}
			default:
				return completions;
		}
	}

	/**
	 * Completes the name after {@code ::}: all methods of the type (static and instance methods) or the instance
	 * methods of the receiver, and {@code new} after a type. Methods that match the expected functional interface
	 * are rated higher.
	 */
	private static List<CodeCompletion> completeMethodReference(Context ctx, NameNode node, @Nullable Value qualifier, String prefix, int begin, int end, Expectation expectation) {
		List<CodeCompletion> completions = new ArrayList<>();
		if (qualifier == null) {
			return completions;
		}
		boolean bound = qualifier.getKind() == Value.Kind.OBJECT;
		Class<?> clazz = Members.getTargetClass(ctx, qualifier);
		if (clazz == null) {
			// the literal null; for a value that happens to be null, the declared type counts
			throw ctx.error(node, "Cannot access members of null");
		}
		if (!clazz.isPrimitive()) {
			for (Method method : Members.getMethods(ctx, clazz, null, false, true)) {
				if (bound && Modifier.isStatic(method.getModifiers())) {
					continue;
				}
				MethodReferences.Target target = MethodReferences.forCompletion(qualifier, clazz, bound, method);
				TypeMatch typeMatch = MethodReferences.matchesExpectation(target, expectation) ? TypeMatch.FULL : TypeMatch.NONE;
				MatchRating rating = MatchRatings.create(MatchRatings.rateStringMatch(prefix, method.getName()), typeMatch, false);
				completions.add(CodeCompletionFactory.methodReferenceCompletion(JavaExecutable.of(method), begin, end, rating));
			}
		}
		if (!bound && MethodReferenceNode.CONSTRUCTOR_NAME.startsWith(prefix)) {
			MatchRating rating = MatchRatings.create(MatchRatings.rateStringMatch(MethodReferenceNode.CONSTRUCTOR_NAME, prefix), TypeMatch.NONE, false);
			completions.add(CodeCompletionFactory.keywordCompletion(MethodReferenceNode.CONSTRUCTOR_NAME, begin, end, rating));
		}
		return completions;
	}

	/*
	 * Literals
	 */
	static List<CodeCompletion> completeLiteral(LiteralNode node, CompletionRequest request) {
		String text = node.getText();
		if (text.startsWith("\"\"\"")) {
			// providers complete names, e.g. of files, not texts of several lines
			return ImmutableList.of();
		}
		if (text.startsWith("\"")) {
			return completeStringLiteral(node, request);
		}
		if (text.equals("null") || text.equals("true") || text.equals("false")) {
			List<CodeCompletion> completions = new ArrayList<>();
			Class<?> type = text.equals("null") ? null : boolean.class;
			addKeywordCompletion(completions, text, type, request.getTextToComplete(), request.getInsertionBegin(), request.getInsertionEnd(), request.getExpectation());
			return completions;
		}
		return ImmutableList.of();
	}

	private static List<CodeCompletion> completeStringLiteral(LiteralNode node, CompletionRequest request) {
		Context ctx = (Context) request.getContext();
		CallerContext callerContext = request.getExpectation().getCallerContext();
		if (callerContext == null) {
			return ImmutableList.of();
		}
		String text = node.getText();
		boolean closed = text.length() >= 2 && text.endsWith("\"") && !text.endsWith("\\\"");
		int textStart = node.getStart() + 1;
		int textEnd = closed ? node.getEnd() - 1 : getEndOfUnterminatedStringLiteral(ctx.getText(), request.getCaretPosition(), node.getEnd());
		int tokenEnd = closed ? node.getEnd() : textEnd;
		CompletionInfo info = new CompletionInfo(ctx.getText(), request.getCaretPosition(), node.getStart(), tokenEnd, textStart, textEnd);
		List<CodeCompletion> completions = new ArrayList<>();
		for (GeneralizedExecutable generalizedExecutable : callerContext.getExecutables()) {
			Executable executable = generalizedExecutable.getWrappedExecutable();
			if (executable == null) {
				// providers are registered for executables of classes
				continue;
			}
			for (StringLiteralCompletionProvider provider : ctx.run.config.getStringLiteralCompletionProviders(executable, callerContext.getParameterIndex())) {
				completions.addAll(provider.getCodeCompletions(info, request.getCompletionMode(), callerContext));
			}
		}
		return completions;
	}

	/**
	 * An unterminated string literal extends to the end of the text. For completions, it ends like in Zenodot 1
	 * at the first ')', ' ' or ',' after the caret, e.g. in {@code new File("/dir/fi^)}, so that these characters
	 * are not replaced.
	 */
	private static int getEndOfUnterminatedStringLiteral(String text, int caretPosition, int literalEnd) {
		for (int i = caretPosition; i < literalEnd; i++) {
			char c = text.charAt(i);
			if (c == ')' || c == ' ' || c == ',') {
				return i;
			}
		}
		return literalEnd;
	}

	/*
	 * Other nodes
	 */
	static List<CodeCompletion> completeThis(ThisNode node, CompletionRequest request) {
		Context ctx = (Context) request.getContext();
		List<CodeCompletion> completions = new ArrayList<>();
		addKeywordCompletion(completions, "this", ctx.getThisUnchecked().getDeclaredClass(), request.getTextToComplete(), request.getInsertionBegin(), request.getInsertionEnd(), request.getExpectation());
		return completions;
	}

	/**
	 * Completes an operator like {@code instanceof} that is still being typed. Like Zenodot 1, the completion
	 * contains a trailing space.
	 */
	static List<CodeCompletion> completeOperator(IncompleteOperatorNode node, CompletionRequest request) {
		String prefix = node.getPrefix();
		int begin = node.getEnd() - prefix.length();
		int end = node.getEnd();
		List<CodeCompletion> completions = new ArrayList<>();
		for (String operator : node.getCandidates()) {
			StringMatch stringMatch = MatchRatings.rateStringMatch(prefix, operator);
			MatchRating rating = MatchRatings.create(stringMatch, TypeMatch.NONE, false);
			completions.add(CodeCompletionFactory.keywordCompletion(operator + " ", begin, end, rating));
		}
		return completions;
	}

	static List<CodeCompletion> completeError(ErrorNode node, CompletionRequest request) {
		if (node.getStart() != node.getEnd() || node.getStart() != request.getCaretPosition()) {
			return ImmutableList.of();
		}
		NameNode emptyName = new NameNode(node.getStart(), node.getEnd(), "");
		CompletionRequest nameRequest = new CompletionRequest(emptyName, request.getContext(), request.getCaretPosition(), null, request.getExpectation(), CompletionRequest.NameContext.EXPRESSION);
		return completeName(emptyName, nameRequest);
	}

	/**
	 * Completes an unqualified case label of an enum switch with the constants of the enum. Other names are not
	 * valid there.
	 */
	static List<CodeCompletion> completeEnumConstants(Context ctx, Node label, Class<?> enumClass) {
		NameNode name = label instanceof NameNode ? (NameNode) label : new NameNode(label.getStart(), label.getEnd(), "");
		CompletionRequest request = new CompletionRequest(name, ctx, ctx.run.caretPosition, null, Expectation.hint(enumClass), CompletionRequest.NameContext.EXPRESSION);
		String prefix = request.getTextToComplete();
		List<CodeCompletion> completions = new ArrayList<>();
		for (GeneralizedField constant : Switches.getEnumConstants(ctx, enumClass)) {
			MatchRating rating = MatchRatings.create(MatchRatings.rateStringMatch(prefix, constant.getName()), TypeMatch.FULL, false);
			completions.add(CodeCompletionFactory.fieldCompletion(constant, request.getInsertionBegin(), request.getInsertionEnd(), rating));
		}
		return completions;
	}

	private Completions() {}

}
