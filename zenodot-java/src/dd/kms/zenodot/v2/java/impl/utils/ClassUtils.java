package dd.kms.zenodot.v2.java.impl.utils;

import dd.kms.zenodot.v2.core.common.Nullable;

/**
 * Provides utility methods for class names.
 */
public class ClassUtils
{
	/**
	 * Loads a class without initializing it. Naming a class in a script must not run its static initializer: that
	 * would run code before an access listener sees an access, even in analysis and completion runs. The class is
	 * initialized on the first access to a static member or constructor, which the listeners see.
	 */
	@Nullable
	public static Class<?> getClassUnchecked(String className) {
		try {
			return loadClass(className);
		} catch (ClassNotFoundException | NoClassDefFoundError e) {
			return null;
		}
	}

	/**
	 * Loads a class with the class loader of Zenodot, like {@link Class#forName(String)}, but without initializing
	 * it (see {@link #getClassUnchecked(String)})
	 */
	public static Class<?> loadClass(String className) throws ClassNotFoundException {
		return Class.forName(className, false, ClassUtils.class.getClassLoader());
	}

	public static int lastIndexOfPathSeparator(String path) {
		return Math.max(path.lastIndexOf('.'), path.lastIndexOf('$'));
	}

	public static String getParentPath(String path) {
		int lastSeparatorIndex = lastIndexOfPathSeparator(path);
		return lastSeparatorIndex < 0 ? null : path.substring(0, lastSeparatorIndex);
	}

	public static String getLeafOfPath(String path) {
		int lastSeparatorIndex = lastIndexOfPathSeparator(path);
		return path.substring(lastSeparatorIndex + 1);
	}

	/**
	 * When referencing classes in the source code, a dot ({@code .}) is used to separate
	 * <ul>
	 *     <li>subpackage names from their parent package names,</li>
	 *     <li>top level class names from package names, and</li>
	 *     <li>inner class names from their parent class names.</li>
	 * </ul>
	 * However, when referencing a class via reflection, inner class names must be separated
	 * from their parent class names with a dollar sign ({@code $}). We call class names in
	 * the former style <b>regular class names</b> and class names in the latter style
	 * <b>normalized class names</b>.
	 *
	 * @throws ClassNotFoundException if the class does not exist or cannot be loaded otherwise
	 */
	public static String normalizeClassName(String qualifiedClassName) throws ClassNotFoundException {
		int dollarPos = qualifiedClassName.indexOf('$');
		if (dollarPos >= 0) {
			String innerClassNamePart = qualifiedClassName.substring(dollarPos);
			if (innerClassNamePart.indexOf('.') >= 0) {
				// inner class name part contains '$' and '.'
				throw new ClassNotFoundException("Invalid class name '" + qualifiedClassName + "'");
			}
			if (getClassUnchecked(qualifiedClassName) != null) {
				return qualifiedClassName;
			}
		} else {
			for (int endPosTopLevelClassName = qualifiedClassName.length(); endPosTopLevelClassName >= 0; endPosTopLevelClassName = qualifiedClassName.lastIndexOf('.', endPosTopLevelClassName - 1)) {
				String topLevelClassName = qualifiedClassName.substring(0, endPosTopLevelClassName);
				String remainderClassName = qualifiedClassName.substring(endPosTopLevelClassName).replace('.', '$');
				String normalizedClassName = topLevelClassName + remainderClassName;
				if (getClassUnchecked(normalizedClassName) != null) {
					return normalizedClassName;
				}
			}
		}
		throw new ClassNotFoundException("Unknown class '" + qualifiedClassName + "'");
	}

	/**
	 * Returns the regular class name of a fully qualified class name. See {@link #normalizeClassName(String)}
	 * for an explanation of regular and normalized class names.
	 */
	public static String getRegularClassName(String qualifiedClassName) {
		return qualifiedClassName.replace('$', '.');
	}
}
