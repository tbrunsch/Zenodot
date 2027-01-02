package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.access.AccessKind;
import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.core.nodes.Node;
import dd.kms.zenodot.v2.core.parselets.NameNode;
import dd.kms.zenodot.v2.java.api.eval.Value;
import dd.kms.zenodot.v2.java.api.tags.PackageRef;
import dd.kms.zenodot.v2.java.impl.classes.ClassDataProvider;
import dd.kms.zenodot.v2.java.impl.classes.ImportedClass;
import dd.kms.zenodot.v2.java.syntax.nodes.TypeNode;
import dd.kms.zenodot.v2.java.syntax.nodes.WildcardTypeNode;
import dd.kms.zenodot.v2.java.types.JavaType;
import dd.kms.zenodot.v2.java.types.JavaTypes;

import java.util.ArrayList;
import java.util.List;

/**
 * Resolution of type names
 */
final class Types
{
	/**
	 * Resolves a type, e.g. {@code java.util.Map.Entry<String, Integer>[]}. A generic class without type arguments is a
	 * raw type. If the number of type arguments is wrong, they are unknown.
	 */
	static JavaType resolve(Context ctx, TypeNode typeNode) {
		JavaType type = resolveCreatedType(ctx, typeNode);
		if (typeNode.isDiamond() && ctx.run.caretPosition < 0) {
			// during code completion, the type arguments may still be missing
			throw ctx.error(typeNode, "'<>' is only allowed when an object is created. Specify the type arguments instead.");
		}
		return type;
	}

	/**
	 * Like {@link #resolve(Context, TypeNode)}, but also for the diamond operator, which is only allowed when an object is created
	 */
	static JavaType resolveCreatedType(Context ctx, TypeNode typeNode) {
		List<NameNode> nameParts = typeNode.getNameParts();
		Value current = null;
		for (NameNode namePart : nameParts) {
			ctx.completeTypeIfTarget(namePart, current);
			current = resolveNamePart(ctx, namePart, current);
		}
		if (current == null || current.getKind() != Value.Kind.TYPE) {
			String name = current == null ? "" : current.getPackageName();
			throw ctx.error(typeNode, "Unknown class '" + name + "'");
		}
		List<JavaType> typeArguments = resolveTypeArguments(ctx, typeNode.getTypeArguments());
		JavaType type = current.getDeclaredType();
		if (!typeArguments.isEmpty()) {
			Class<?> clazz = type.toClass();
			type = clazz.getTypeParameters().length == typeArguments.size()
				? JavaTypes.parameterized(clazz, typeArguments)
				: JavaTypes.withUnknownArguments(clazz);
		}
		return getArrayType(type, typeNode.getDimensions());
	}

	static List<JavaType> resolveTypeArguments(Context ctx, List<Node> typeArguments) {
		List<JavaType> types = new ArrayList<>();
		for (Node typeArgument : typeArguments) {
			types.add(resolveTypeArgument(ctx, typeArgument));
		}
		return types;
	}

	private static JavaType resolveTypeArgument(Context ctx, Node typeArgument) {
		if (typeArgument instanceof WildcardTypeNode) {
			WildcardTypeNode wildcard = (WildcardTypeNode) typeArgument;
			if (wildcard.getBound() == null) {
				return JavaTypes.WILDCARD;
			}
			JavaType bound = resolveTypeArgument(ctx, wildcard.getBound());
			return wildcard.isLowerBound() ? JavaTypes.wildcardSuper(bound) : JavaTypes.wildcardExtends(bound);
		}
		JavaType type = resolve(ctx, (TypeNode) typeArgument);
		if (type.isPrimitive()) {
			throw ctx.error(typeArgument, "Type arguments must not be primitive");
		}
		return type;
	}

	/**
	 * Returns whether the type is the reserved type name {@code var} of a local variable, a for-each variable or a
	 * lambda parameter, whose type is inferred. Everywhere else, {@code var} is an ordinary identifier.
	 */
	static boolean isVar(Context ctx, TypeNode typeNode) {
		List<NameNode> nameParts = typeNode.getNameParts();
		if (nameParts.size() != 1 || !nameParts.get(0).getName().equals("var")) {
			return false;
		}
		ctx.completeTypeIfTarget(nameParts.get(0), null);
		if (typeNode.getDimensions() > 0) {
			throw ctx.error(typeNode, "'var' is not allowed with array brackets");
		}
		if (!typeNode.getTypeArguments().isEmpty()) {
			throw ctx.error(typeNode, "'var' is not allowed with type arguments");
		}
		return true;
	}

	/**
	 * Resolves one part of a qualified name as class or package
	 *
	 * @param qualifier		{@code null}, a package or a type
	 * @return	a type or a package value
	 */
	static Value resolveNamePart(Context ctx, NameNode namePart, @Nullable Value qualifier) {
		String name = namePart.getName();
		if (name.isEmpty()) {
			// the parser has reported the missing name
			throw new Signals.SyntaxErrorReached(namePart);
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
			List<ImportedClass> importedClasses = ctx.run.classDataProvider.findImportedClasses(name);
			if (importedClasses.size() > 1) {
				throw ctx.error(namePart, ClassDataProvider.describeAmbiguity(name, importedClasses));
			}
			if (importedClasses.size() == 1) {
				Class<?> clazz = importedClasses.get(0).getImportedClass();
				ctx.recordConstruct(namePart, clazz, AccessKind.REFERENCE);
				return Value.ofType(JavaTypes.of(clazz));
			}
			return tryPackage(ctx, namePart, name);
		}
		if (qualifier.getKind() == Value.Kind.TYPE) {
			Class<?> innerClass = ClassDataProvider.getMemberType(qualifier.getDeclaredClass(), name);
			if (innerClass != null) {
				ctx.recordConstruct(namePart, innerClass, AccessKind.REFERENCE);
				return Value.ofType(JavaTypes.of(innerClass));
			}
			return null;
		}
		if (qualifier.getKind() == Value.Kind.PACKAGE) {
			String packageName = qualifier.getPackageName();
			Class<?> clazz = ctx.run.classDataProvider.getClassInPackage(packageName, name);
			if (clazz != null) {
				ctx.recordConstruct(namePart, clazz, AccessKind.REFERENCE);
				return Value.ofType(JavaTypes.of(clazz));
			}
			return tryPackage(ctx, namePart, packageName + "." + name);
		}
		return null;
	}

	/**
	 * Resolves one part of the canonical name in an import: the first part must be a package, because imports
	 * do not use other imports
	 */
	static Value resolveCanonicalNamePart(Context ctx, NameNode namePart, @Nullable Value qualifier) {
		if (qualifier != null) {
			return resolveNamePart(ctx, namePart, qualifier);
		}
		String name = namePart.getName();
		if (name.isEmpty()) {
			// the parser has reported the missing name
			throw new Signals.SyntaxErrorReached(namePart);
		}
		Value value = tryPackage(ctx, namePart, name);
		if (value == null) {
			throw ctx.error(namePart, "Unknown package '" + name + "'");
		}
		return value;
	}

	@Nullable
	private static Value tryPackage(Context ctx, NameNode namePart, String packageName) {
		if (!ClassDataProvider.packageExists(packageName)) {
			return null;
		}
		ctx.recordConstruct(namePart, new PackageRef(packageName), AccessKind.REFERENCE);
		return Value.ofPackage(packageName);
	}

	static JavaType getArrayType(JavaType componentType, int dimensions) {
		JavaType type = componentType;
		for (int i = 0; i < dimensions; i++) {
			type = JavaTypes.arrayOf(type);
		}
		return type;
	}
}
