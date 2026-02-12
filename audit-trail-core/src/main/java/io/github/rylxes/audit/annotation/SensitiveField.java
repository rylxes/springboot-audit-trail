package io.github.rylxes.audit.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a field as sensitive. Sensitive fields are automatically masked
 * in audit event old/new values.
 *
 * <pre>
 * {
 *     &#64;code
 *     public class User {
 *         private String email;
 *
 *         &#64;SensitiveField
 *         private String password;
 *
 *         @SensitiveField(mask = "****-****-****-")
 *         private String creditCard;
 *     }
 * }
 * </pre>
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface SensitiveField {

    /** The mask value to replace the field's actual value with. */
    String mask() default "***MASKED***";
}
