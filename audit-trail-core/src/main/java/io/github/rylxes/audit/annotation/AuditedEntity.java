package io.github.rylxes.audit.annotation;

import io.github.rylxes.audit.model.AuditAction;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a JPA entity for automatic audit logging of lifecycle events.
 * Inspired by Laravel's LogsActivity trait.
 *
 * <p>
 * When placed on an {@code @Entity} class, CREATE, UPDATE, and DELETE
 * events are automatically captured with old/new value diffs.
 * </p>
 *
 * <pre>
 * {@code
 * &#64;AuditedEntity(
 *     logName = "users",
 *     events = {AuditAction.CREATE, AuditAction.UPDATE, AuditAction.DELETE},
 *     logOnly = {"name", "email", "status"},
 *     ignoredFields = {"updatedAt", "lastLoginAt"}
 * )
 * @Entity
 * public class User { ... }
 * }
 * </pre>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface AuditedEntity {

    /** Log channel name. */
    String logName() default "default";

    /** Which entity lifecycle events to log. Default: CREATE, UPDATE, DELETE. */
    AuditAction[] events() default { AuditAction.CREATE, AuditAction.UPDATE, AuditAction.DELETE };

    /** Specific fields to track. Empty = all fields. */
    String[] logOnly() default {};

    /** Fields to exclude from tracking. */
    String[] ignoredFields() default {};

    /** Description template. Use :event as placeholder for action name. */
    String descriptionTemplate() default ":subjectType was :event";
}
