package dd.kms.zenodot.v2.java.common;

import java.util.List;

/**
 * Scans the fields of a class considering three optional built-in filters.
 */
public interface FieldScanner
{
	List<GeneralizedField> getFields(Class<?> clazz);
}
