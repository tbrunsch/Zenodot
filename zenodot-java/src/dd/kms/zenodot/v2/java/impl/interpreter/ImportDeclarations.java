package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.java.api.completion.CompletionRequest;
import dd.kms.zenodot.v2.java.api.eval.Expectation;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.common.GeneralizedField;
import dd.kms.zenodot.v2.java.impl.classes.ClassDataProvider;
import dd.kms.zenodot.v2.java.impl.classes.ImportedClass;
import dd.kms.zenodot.v2.java.impl.classes.StaticImport;
import dd.kms.zenodot.v2.java.syntax.nodes.ImportNode;
import dd.kms.zenodot.v2.java.types.JavaTypes;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Imports of a script and the lookup of statically imported members. The imports belong to the run: they are
 * added to its {@link ClassDataProvider}, which also holds the imports of the settings.
 */
final class ImportDeclarations
{
	/**
	 * Resolves the imported name and adds the import to the run. A misplaced import has been reported by the
	 * parser; it is resolved anyway so that code completion works in it.
	 */
	static Value evaluate(ImportNode node, Context ctx) {
		ClassDataProvider classDataProvider = ctx.run.classDataProvider;
		String source = ClassDataProvider.getScriptSource(node.getStart());
		List<NameNode> nameParts = node.getNameParts();
		CompletionRequest.NameContext nameContext = node.isStatic() ? CompletionRequest.NameContext.STATIC_IMPORT : CompletionRequest.NameContext.IMPORT;
		boolean isSingleStaticImport = node.isStatic() && !node.isOnDemand();
		int numQualifierParts = isSingleStaticImport ? nameParts.size() - 1 : nameParts.size();
		Value qualifier = null;
		for (int i = 0; i < numQualifierParts; i++) {
			NameNode namePart = nameParts.get(i);
			ctx.completeIfTarget(namePart, qualifier, Expectation.NONE, nameContext);
			qualifier = Types.resolveCanonicalNamePart(ctx, namePart, qualifier);
		}
		if (isSingleStaticImport) {
			NameNode memberName = nameParts.get(nameParts.size() - 1);
			ctx.completeIfTarget(memberName, qualifier, Expectation.NONE, nameContext);
			if (qualifier == null) {
				throw ctx.error(node, "A static import needs a class and a member name");
			}
			Class<?> clazz = requireClass(ctx, nameParts.get(numQualifierParts - 1), qualifier);
			if (memberName.isEmpty()) {
				// the parser has reported the missing name
				throw new Signals.SyntaxErrorReached(memberName);
			}
			importStaticMember(ctx, memberName, clazz, source);
		} else if (node.isOnDemand()) {
			NameNode lastPart = nameParts.get(nameParts.size() - 1);
			if (qualifier.getKind() == Value.Kind.PACKAGE && !node.isStatic()) {
				classDataProvider.addOnDemandImport(qualifier.getPackageName(), source);
			} else {
				Class<?> clazz = requireClass(ctx, lastPart, qualifier);
				if (node.isStatic()) {
					classDataProvider.addStaticOnDemandImport(clazz, source);
				} else {
					classDataProvider.addOnDemandImport(clazz, source);
				}
			}
		} else {
			NameNode lastPart = nameParts.get(nameParts.size() - 1);
			Class<?> clazz = requireClass(ctx, lastPart, qualifier);
			importClass(ctx, lastPart, clazz, source);
		}
		return Value.VOID;
	}

	private static Class<?> requireClass(Context ctx, NameNode namePart, Value value) {
		if (value.getKind() != Value.Kind.TYPE) {
			throw ctx.error(namePart, "Expected a class, but found package '" + value.getPackageName() + "'");
		}
		return value.getDeclaredClass();
	}

	private static void importClass(Context ctx, NameNode nameNode, Class<?> clazz, String source) {
		ImportedClass conflictingImport = ctx.run.classDataProvider.addSingleTypeImport(clazz, source);
		if (conflictingImport != null) {
			throw ctx.error(nameNode, ClassDataProvider.describeConflict(conflictingImport, clazz, source));
		}
	}

	/**
	 * Imports the static fields, methods and member types named {@code memberName}. One of them must exist, as in
	 * Java (JLS 7.5.3).
	 */
	private static void importStaticMember(Context ctx, NameNode memberName, Class<?> clazz, String source) {
		String name = memberName.getName();
		boolean hasField = Members.findField(ctx, Value.ofType(JavaTypes.of(clazz)), name) != null;
		boolean hasMethod = !Members.getMethods(ctx, clazz, name, true, true).isEmpty();
		Class<?> memberType = ClassDataProvider.getMemberType(clazz, name);
		if (memberType != null && !Modifier.isStatic(memberType.getModifiers())) {
			memberType = null;
		}
		if (!hasField && !hasMethod && memberType == null) {
			throw ctx.error(memberName, "Unknown static member '" + name + "' of class '" + clazz.getName() + "'");
		}
		if (hasField || hasMethod) {
			ctx.run.classDataProvider.addSingleStaticImport(clazz, name, source);
		}
		if (memberType != null) {
			ctx.recordConstruct(memberName, memberType, AccessKind.REFERENCE);
			importClass(ctx, memberName, memberType, source);
		}
	}

	/**
	 * Accesses the statically imported field {@code node}, or returns {@code null} if no such field is imported.
	 * Single static imports shadow static imports on demand.
	 */
	@Nullable
	static Value accessImportedField(Context ctx, NameNode node) {
		ClassDataProvider classDataProvider = ctx.run.classDataProvider;
		String name = node.getName();
		Value value = accessImportedField(ctx, node, classDataProvider.getSingleStaticImports(name));
		return value != null ? value : accessImportedField(ctx, node, classDataProvider.getStaticOnDemandImports());
	}

	@Nullable
	private static Value accessImportedField(Context ctx, NameNode node, List<StaticImport> staticImports) {
		String name = node.getName();
		Map<Object, StaticImport> importsByField = new LinkedHashMap<>();
		for (StaticImport staticImport : staticImports) {
			GeneralizedField field = Members.findField(ctx, Value.ofType(JavaTypes.of(staticImport.getImportingClass())), name);
			if (field != null) {
				importsByField.putIfAbsent(field.getWrappedField(), staticImport);
			}
		}
		if (importsByField.isEmpty()) {
			return null;
		}
		if (importsByField.size() > 1) {
			List<String> candidates = importsByField.values().stream()
				.map(staticImport -> staticImport.getImportingClass().getCanonicalName() + "." + name + " (" + staticImport.getSource() + ")")
				.collect(Collectors.toList());
			int last = candidates.size() - 1;
			throw ctx.error(node, "Reference to '" + name + "' is ambiguous: " + String.join(", ", candidates.subList(0, last)) + " and " + candidates.get(last));
		}
		Class<?> importingClass = importsByField.values().iterator().next().getImportingClass();
		return Members.accessField(ctx, node, node, Value.ofType(JavaTypes.of(importingClass)));
	}

	/**
	 * Returns the statically imported methods named {@code name}. Single static imports shadow static imports on
	 * demand. All imported methods with the name are candidates of the overload resolution (JLS 15.12.1).
	 */
	static List<Method> findImportedMethods(Context ctx, String name) {
		ClassDataProvider classDataProvider = ctx.run.classDataProvider;
		List<Method> methods = findImportedMethods(ctx, name, classDataProvider.getSingleStaticImports(name));
		return methods.isEmpty() ? findImportedMethods(ctx, name, classDataProvider.getStaticOnDemandImports()) : methods;
	}

	private static List<Method> findImportedMethods(Context ctx, String name, List<StaticImport> staticImports) {
		Set<Method> methods = new LinkedHashSet<>();
		for (StaticImport staticImport : staticImports) {
			methods.addAll(Members.getMethods(ctx, staticImport.getImportingClass(), name, true, true));
		}
		return new ArrayList<>(methods);
	}
}
