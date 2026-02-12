package io.github.rylxes.audit.annotation;

import io.github.rylxes.audit.model.AuditAction;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a method for audit logging via AOP.
 *
 * <p>
 * When placed on a service/controller method, the audit trail library
 * will automatically record an audit event whenever the method is invoked.
 * </p>
 *
 * <pre>{@code
 * &#64;Auditable(action = AuditAction.UPDATE, entityType = "Order",
 *            entityIdExpression = "#orderId")
 * public Mono<Order> updateOrder(Long orderId, OrderDto dto) { ... }
 * }</pre>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Auditable {

    /** The audit action type. */
    AuditAction action() default AuditAction.CUSTOM;

    /** The entity type label (defaults to class name of return type). */
    String entityType() default "";

    /** SpEL expression to resolve the entity ID from method arguments. */
    String entityIdExpression() default "";

    /** Description template. Use :action as placeholder. */
    String description() default "";

    /** Log channel name. */
    String logName() default "default";

    /** Field names to mask in the audit record. */
    String[] maskedFields() default {};
}
