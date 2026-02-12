package io.github.rylxes.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.rylxes.audit.model.AuditAction;
import io.github.rylxes.audit.model.AuditEvent;
import io.github.rylxes.audit.resolver.CauserResolver;
import io.github.rylxes.audit.service.AuditService;
import io.github.rylxes.audit.util.DiffUtil;
import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Fluent API for recording audit events, inspired by Laravel's activity()
 * helper.
 *
 * <pre>{@code
 * // Simple
 * activity.log("User exported report");
 *
 * // Detailed
 * activity
 *         .on(order)
 *         .by(currentUser)
 *         .withProperties(Map.of("channel", "web"))
 *         .log("Order was shipped");
 *
 * // Named log channel
 * activity.useLog("payments")
 *         .on(payment)
 *         .event("refund")
 *         .log("Payment refunded");
 * }</pre>
 *
 * <p>
 * Each call chain creates a fresh builder. Thread-safe.
 * </p>
 */
@Slf4j
public class ActivityLogger {

    private final AuditService auditService;
    private final CauserResolver causerResolver;
    private final ObjectMapper objectMapper;

    public ActivityLogger(AuditService auditService, CauserResolver causerResolver, ObjectMapper objectMapper) {
        this.auditService = auditService;
        this.causerResolver = causerResolver;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
    }

    /**
     * Start a new activity log entry on the default log channel.
     */
    public ActivityLogBuilder activity() {
        return new ActivityLogBuilder("default");
    }

    /**
     * Start a new activity log entry on a named log channel.
     */
    public ActivityLogBuilder activity(String logName) {
        return new ActivityLogBuilder(logName != null ? logName : "default");
    }

    /**
     * Shorthand: Log a simple description on the default channel.
     */
    public void log(String description) {
        activity().log(description);
    }

    // -----------------------------------------------------------------------
    // Builder
    // -----------------------------------------------------------------------

    public class ActivityLogBuilder {

        private final AuditEvent.AuditEventBuilder builder;
        private Object subjectEntity;
        private Object oldEntity;
        private Object newEntity;
        private boolean anonymousCauser = false;
        private boolean causerSet = false;

        private ActivityLogBuilder(String logName) {
            this.builder = AuditEvent.builder().logName(logName);
        }

        /** Set the subject entity (what was acted upon). */
        public ActivityLogBuilder on(Object entity) {
            this.subjectEntity = entity;
            if (entity != null) {
                builder.subjectType(entity.getClass().getSimpleName());
                builder.subjectId(resolveEntityId(entity));
            }
            return this;
        }

        /** Alias for {@link #on(Object)}. */
        public ActivityLogBuilder performedOn(Object entity) {
            return on(entity);
        }

        /** Set the causer (who performed the action). */
        public ActivityLogBuilder by(Object causer) {
            this.causerSet = true;
            if (causer != null) {
                builder.causerType(causer.getClass().getSimpleName());
                builder.causerId(resolveEntityId(causer));
                builder.causerName(resolveEntityName(causer));
            }
            return this;
        }

        /** Alias for {@link #by(Object)}. */
        public ActivityLogBuilder causedBy(Object causer) {
            return by(causer);
        }

        /** Mark the action as anonymous. */
        public ActivityLogBuilder byAnonymous() {
            this.anonymousCauser = true;
            this.causerSet = true;
            return this;
        }

        /** Set the audit action. */
        public ActivityLogBuilder event(AuditAction action) {
            builder.action(action);
            return this;
        }

        /** Set a custom event name (maps to AuditAction.CUSTOM with description). */
        public ActivityLogBuilder event(String eventName) {
            builder.action(AuditAction.CUSTOM);
            return this;
        }

        /** Set old values (before state). */
        public ActivityLogBuilder withOldValues(Object oldValues) {
            this.oldEntity = oldValues;
            return this;
        }

        /** Set new values (after state). */
        public ActivityLogBuilder withNewValues(Object newValues) {
            this.newEntity = newValues;
            return this;
        }

        /** Set custom properties/metadata. */
        public ActivityLogBuilder withProperties(Map<String, Object> properties) {
            try {
                builder.properties(objectMapper.writeValueAsString(properties));
            } catch (Exception e) {
                log.warn("Failed to serialize properties: {}", e.getMessage());
            }
            return this;
        }

        /** Set a custom property. */
        public ActivityLogBuilder withProperty(String key, Object value) {
            return withProperties(Map.of(key, value));
        }

        /** Set a custom timestamp. */
        public ActivityLogBuilder createdAt(Instant timestamp) {
            builder.timestamp(timestamp);
            return this;
        }

        /** Set the log channel. */
        public ActivityLogBuilder useLog(String logName) {
            builder.logName(logName);
            return this;
        }

        /** Tap into the builder for custom modifications. */
        public ActivityLogBuilder tap(Consumer<AuditEvent.AuditEventBuilder> customizer) {
            customizer.accept(builder);
            return this;
        }

        /**
         * Record the activity with the given description.
         * This is the terminal operation that fires the event.
         */
        public void log(String description) {
            builder.description(description);

            // Auto-resolve causer if not explicitly set
            if (!causerSet && !anonymousCauser && causerResolver != null) {
                builder.causerId(causerResolver.getCauserId());
                builder.causerName(causerResolver.getCauserName());
                builder.causerType(causerResolver.getCauserType());
            }

            // Serialize old/new values
            if (oldEntity != null) {
                builder.oldValues(DiffUtil.toJson(oldEntity, objectMapper));
            }
            if (newEntity != null) {
                builder.newValues(DiffUtil.toJson(newEntity, objectMapper));
            }

            // Compute diff
            AuditEvent event = builder.build();
            if (event.getOldValues() != null && event.getNewValues() != null) {
                String diff = DiffUtil.computeDiff(event.getOldValues(), event.getNewValues(), objectMapper);
                if (diff != null) {
                    event = event.toBuilder().diff(diff).build();
                }
            }

            auditService.recordSync(event);
        }
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    private String resolveEntityId(Object entity) {
        if (entity == null)
            return null;
        if (entity instanceof String)
            return (String) entity;
        if (entity instanceof Number)
            return entity.toString();

        // Try common ID field/method names
        try {
            var idField = findIdField(entity.getClass());
            if (idField != null) {
                idField.setAccessible(true);
                Object id = idField.get(entity);
                return id != null ? id.toString() : null;
            }
        } catch (Exception e) {
            // Fall through
        }

        try {
            var getIdMethod = entity.getClass().getMethod("getId");
            Object id = getIdMethod.invoke(entity);
            return id != null ? id.toString() : null;
        } catch (Exception e) {
            return entity.toString();
        }
    }

    private String resolveEntityName(Object entity) {
        if (entity == null)
            return null;
        if (entity instanceof String)
            return (String) entity;

        try {
            var method = entity.getClass().getMethod("getName");
            Object name = method.invoke(entity);
            return name != null ? name.toString() : null;
        } catch (Exception e) {
            // Try getUsername
            try {
                var method = entity.getClass().getMethod("getUsername");
                Object name = method.invoke(entity);
                return name != null ? name.toString() : null;
            } catch (Exception e2) {
                return null;
            }
        }
    }

    private java.lang.reflect.Field findIdField(Class<?> clazz) {
        Class<?> current = clazz;
        while (current != null && current != Object.class) {
            for (var field : current.getDeclaredFields()) {
                if ("id".equalsIgnoreCase(field.getName())) {
                    return field;
                }
                // Check for JPA @Id annotation
                for (var ann : field.getAnnotations()) {
                    if (ann.annotationType().getSimpleName().equals("Id")) {
                        return field;
                    }
                }
            }
            current = current.getSuperclass();
        }
        return null;
    }
}
