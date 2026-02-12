package io.github.rylxes.audit.jpa;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.rylxes.audit.AuditToggle;
import io.github.rylxes.audit.annotation.AuditedEntity;
import io.github.rylxes.audit.model.AuditAction;
import io.github.rylxes.audit.model.AuditEvent;
import io.github.rylxes.audit.resolver.CauserResolver;
import io.github.rylxes.audit.service.AuditService;
import io.github.rylxes.audit.util.DiffUtil;
import jakarta.persistence.*;
import lombok.extern.slf4j.Slf4j;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * JPA EntityListener that automatically captures CREATE, UPDATE, DELETE events
 * for entities annotated with {@link AuditedEntity}.
 *
 * <p>
 * Uses a snapshot mechanism to capture old values before UPDATE operations.
 * </p>
 */
@Slf4j
public class AuditEntityListener {

    private static AuditService auditService;
    private static CauserResolver causerResolver;
    private static ObjectMapper objectMapper;

    /**
     * Thread-local snapshot storage for old values (before update).
     */
    private static final Map<String, String> snapshots = new ConcurrentHashMap<>();

    /**
     * Static setter for injection (called by auto-configuration).
     * JPA EntityListeners cannot use constructor injection.
     */
    public static void configure(AuditService service, CauserResolver resolver, ObjectMapper mapper) {
        auditService = service;
        causerResolver = resolver;
        objectMapper = mapper != null ? mapper : new ObjectMapper();
    }

    @PrePersist
    public void prePersist(Object entity) {
        // No-op: we handle in @PostPersist
    }

    @PostPersist
    public void postPersist(Object entity) {
        recordEvent(entity, AuditAction.CREATE, null);
    }

    @PreUpdate
    public void preUpdate(Object entity) {
        // Snapshot old values before the update
        if (!shouldAudit(entity, AuditAction.UPDATE))
            return;
        String key = snapshotKey(entity);
        String json = DiffUtil.toJson(entity, objectMapper);
        if (json != null) {
            snapshots.put(key, json);
        }
    }

    @PostUpdate
    public void postUpdate(Object entity) {
        String key = snapshotKey(entity);
        String oldJson = snapshots.remove(key);
        recordEvent(entity, AuditAction.UPDATE, oldJson);
    }

    @PreRemove
    public void preRemove(Object entity) {
        recordEvent(entity, AuditAction.DELETE, null);
    }

    private void recordEvent(Object entity, AuditAction action, String oldJson) {
        if (!AuditToggle.isEnabled())
            return;
        if (auditService == null) {
            log.warn("AuditService not configured for AuditEntityListener — skipping event");
            return;
        }
        if (!shouldAudit(entity, action))
            return;

        AuditedEntity annotation = entity.getClass().getAnnotation(AuditedEntity.class);
        if (annotation == null)
            return;

        String entityType = entity.getClass().getSimpleName();
        String entityId = resolveEntityId(entity);
        String newJson = DiffUtil.toJson(entity, objectMapper);

        // Apply field filtering
        if (annotation.logOnly().length > 0) {
            newJson = DiffUtil.filterFields(newJson, annotation.logOnly(), objectMapper);
            if (oldJson != null) {
                oldJson = DiffUtil.filterFields(oldJson, annotation.logOnly(), objectMapper);
            }
        }

        if (annotation.ignoredFields().length > 0) {
            newJson = DiffUtil.removeFields(newJson, annotation.ignoredFields(), objectMapper);
            if (oldJson != null) {
                oldJson = DiffUtil.removeFields(oldJson, annotation.ignoredFields(), objectMapper);
            }
        }

        // Compute description from template
        String description = annotation.descriptionTemplate()
                .replace(":subjectType", entityType)
                .replace(":event", action.name().toLowerCase());

        // Compute diff
        String diff = null;
        if (oldJson != null && newJson != null && action == AuditAction.UPDATE) {
            diff = DiffUtil.computeDiff(oldJson, newJson, objectMapper);
        }

        AuditEvent.AuditEventBuilder builder = AuditEvent.builder()
                .action(action)
                .description(description)
                .subjectType(entityType)
                .subjectId(entityId)
                .logName(annotation.logName())
                .newValues(newJson);

        if (oldJson != null)
            builder.oldValues(oldJson);
        if (diff != null)
            builder.diff(diff);

        if (causerResolver != null) {
            builder.causerId(causerResolver.getCauserId());
            builder.causerName(causerResolver.getCauserName());
            builder.causerType(causerResolver.getCauserType());
        }

        auditService.recordSync(builder.build());
    }

    private boolean shouldAudit(Object entity, AuditAction action) {
        AuditedEntity annotation = entity.getClass().getAnnotation(AuditedEntity.class);
        if (annotation == null)
            return false;
        Set<AuditAction> events = Set.of(annotation.events());
        return events.contains(action);
    }

    private String resolveEntityId(Object entity) {
        try {
            for (var field : entity.getClass().getDeclaredFields()) {
                if (field.isAnnotationPresent(Id.class)) {
                    field.setAccessible(true);
                    Object id = field.get(entity);
                    return id != null ? id.toString() : null;
                }
            }
            // Try superclass
            var current = entity.getClass().getSuperclass();
            while (current != null && current != Object.class) {
                for (var field : current.getDeclaredFields()) {
                    if (field.isAnnotationPresent(Id.class)) {
                        field.setAccessible(true);
                        Object id = field.get(entity);
                        return id != null ? id.toString() : null;
                    }
                }
                current = current.getSuperclass();
            }
            // Fallback: try getId()
            var method = entity.getClass().getMethod("getId");
            Object id = method.invoke(entity);
            return id != null ? id.toString() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private String snapshotKey(Object entity) {
        return entity.getClass().getName() + ":" + resolveEntityId(entity);
    }
}
