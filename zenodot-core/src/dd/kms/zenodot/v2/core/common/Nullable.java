package dd.kms.zenodot.v2.core.common;

import java.lang.annotation.*;

/**
 * Marks fields, parameters and return values that may be {@code null}.
 */
@Documented
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.LOCAL_VARIABLE})
public @interface Nullable
{
}
