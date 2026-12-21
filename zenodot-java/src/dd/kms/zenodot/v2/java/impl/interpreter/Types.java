package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.java.api.eval.JavaTypes;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.api.tags.PackageRef;
import dd.kms.zenodot.v2.java.impl.classes.ClassDataProvider;
import dd.kms.zenodot.v2.java.syntax.nodes.TypeNode;

import java.lang.reflect.Array;
import java.util.List;

/**
 * Resolution of type names
 */
final class Types
{
	/**
	 * Resolves a type, e.g. {@code java.util.Map.Entry<String, Integer>[]}. Type arguments are checked, but
	 * erased.
	 */
	static Class<?> resolve(Context ctx, TypeNode typeNode) {
		List<NameNode> nameParts = typeNode.getNameParts();
		Value current = null;
		for (NameNode namePart : nameParts) {
			ctx.completeTypeIfTarget(namePart, current);
			current = resolveNamePart(ctx, namePart, current, true);
		}
		if (current == null || current.getKind() != Value.Kind.TYPE) {
			String name = current == null ? "" : current.getPackageName();
			throw ctx.error(typeNode, "Unknown class '" + name + "'");
		}
		for (TypeNode typeArgument : typeNode.getTypeArguments()) {
			Class<?> typeArgumentClass = resolve(ctx, typeArgument);
			if (typeArgumentClass.isPrimitive()) {
				throw ctx.error(typeArgument, "Type arguments must not be primitive");
			}
		}
		return getArrayClass(current.getDeclaredClass(), typeNode.getDimensions());
	}

	/**
	 * Resolves one part of a qualified name as class or package
	 *
	 * @param qualifier		{@code null}, a package or a type
	 * @param typeExpected	if true, then the name must not be a variable or field (which is not checked here)
	 * @return	a type or a package value
	 */
	static Value resolveNamePart(Context ctx, NameNode namePart, @Nullable Value qualifier, boolean typeExpected) {
		String name = namePart.getName();
		if (name.isEmpty()) {
			throw ctx.error(namePart, typeExpected ? "Expected a type" : "Expected a name");
		}
		Value value = tryResolveNamePart(ctx, namePart, qualifier);
		if (value != null) {
			return value;
		}
		if (qualifier == null) {
			throw ctx.error(namePart, "Unknown class '" + name + "'");
		}
		if (qualifier.getKind() == Value.Kind.TYPE) {
			throw ctx.error(namePart, "Unknown inner class '" + name + "'");
		}
		throw ctx.error(namePart, "Unknown class or package '" + qualifier.getPackageName() + "." + name + "'");
	}

	@Nullable
	static Value tryResolveNamePart(Context ctx, NameNode namePart, @Nullable Value qualifier) {
		String name = namePart.getName();
		if (qualifier == null) {
			Class<?> clazz = ctx.run.classDataProvider.getImportedClass(name);
			if (clazz != null) {
				ctx.recordConstruct(namePart, clazz);
				return Value.ofType(JavaTypes.of(clazz));
			}
			return tryPackage(ctx, namePart, name);
		}
		if (qualifier.getKind() == Value.Kind.TYPE) {
			Class<?> innerClass = getInnerClass(qualifier.getDeclaredClass(), name);
			if (innerClass != null) {
				ctx.recordConstruct(namePart, innerClass);
				return Value.ofType(JavaTypes.of(innerClass));
			}
			return null;
		}
		if (qualifier.getKind() == Value.Kind.PACKAGE) {
			String packageName = qualifier.getPackageName();
			Class<?> clazz = ClassDataProvider.getClassInPackage(packageName, name);
			if (clazz != null) {
				ctx.recordConstruct(namePart, clazz);
				return Value.ofType(JavaTypes.of(clazz));
			}
			return tryPackage(ctx, namePart, packageName + "." + name);
		}
		return null;
	}

	@Nullable
	private static Value tryPackage(Context ctx, NameNode namePart, String packageName) {
		if (!ClassDataProvider.packageExists(packageName)) {
			return null;
		}
		ctx.recordConstruct(namePart, new PackageRef(packageName));
		return Value.ofPackage(packageName);
	}

	@Nullable
	static Class<?> getInnerClass(@Nullable Class<?> clazz, String name) {
		if (clazz == null) {
			return null;
		}
		for (Class<?> innerClass : clazz.getClasses()) {
			if (innerClass.getSimpleName().equals(name)) {
				return innerClass;
			}
		}
		for (Class<?> innerClass : clazz.getDeclaredClasses()) {
			if (innerClass.getSimpleName().equals(name)) {
				return innerClass;
			}
		}
		return null;
	}

	static Class<?> getArrayClass(Class<?> componentClass, int dimensions) {
		Class<?> clazz = componentClass;
		for (int i = 0; i < dimensions; i++) {
			clazz = Array.newInstance(clazz, 0).getClass();
		}
		return clazz;
	}
}
