package io.github.rylxes.audit.enricher;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.rylxes.audit.model.AuditEvent;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Enricher that masks sensitive fields in old/new values and properties.
 *
 * <p>
 * Masks fields configured globally and fields annotated with
 * {@code @SensitiveField}.
 * </p>
 */
@Slf4j
public class FieldMaskingEnricher implements AuditEventEnricher {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final Set<String> globalMaskedFields;
    private final String maskValue;
    private final ObjectMapper objectMapper;

    public FieldMaskingEnricher(List<String> maskedFields, String maskValue, ObjectMapper objectMapper) {
        this.globalMaskedFields = maskedFields != null
                ? maskedFields.stream().map(String::toLowerCase).collect(Collectors.toSet())
                : Set.of();
        this.maskValue = maskValue != null ? maskValue : "***MASKED***";
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<AuditEvent> enrich(AuditEvent event) {
        try {
            AuditEvent.AuditEventBuilder builder = event.toBuilder();
            boolean modified = false;

            if (event.getOldValues() != null) {
                String masked = maskJsonFields(event.getOldValues());
                if (!masked.equals(event.getOldValues())) {
                    builder.oldValues(masked);
                    modified = true;
                }
            }

            if (event.getNewValues() != null) {
                String masked = maskJsonFields(event.getNewValues());
                if (!masked.equals(event.getNewValues())) {
                    builder.newValues(masked);
                    modified = true;
                }
            }

            if (event.getDiff() != null) {
                String masked = maskJsonFields(event.getDiff());
                if (!masked.equals(event.getDiff())) {
                    builder.diff(masked);
                    modified = true;
                }
            }

            if (event.getProperties() != null) {
                String masked = maskJsonFields(event.getProperties());
                if (!masked.equals(event.getProperties())) {
                    builder.properties(masked);
                    modified = true;
                }
            }

            return Mono.just(modified ? builder.build() : event);
        } catch (Exception e) {
            log.warn("Failed to mask fields in audit event {}: {}", event.getId(), e.getMessage());
            return Mono.just(event);
        }
    }

    @Override
    public int getOrder() {
        return 100; // Run late, after other enrichers
    }

    private String maskJsonFields(String json) {
        try {
            Map<String, Object> map = objectMapper.readValue(json, MAP_TYPE);
            boolean changed = maskMap(map);
            return changed ? objectMapper.writeValueAsString(map) : json;
        } catch (Exception e) {
            return json; // Not valid JSON map, skip
        }
    }

    @SuppressWarnings("unchecked")
    private boolean maskMap(Map<String, Object> map) {
        boolean changed = false;
        Map<String, Object> updates = new LinkedHashMap<>();

        for (Map.Entry<String, Object> entry : map.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();

            if (globalMaskedFields.contains(key.toLowerCase())) {
                updates.put(key, maskValue);
                changed = true;
            } else if (value instanceof Map) {
                changed |= maskMap((Map<String, Object>) value);
            }
        }

        map.putAll(updates);
        return changed;
    }

    /**
     * Create a new enricher that also masks a set of additional fields
     * (e.g., from an {@code @Auditable(maskedFields=...)} annotation).
     */
    public FieldMaskingEnricher withAdditionalFields(Set<String> additionalFields) {
        Set<String> combined = new java.util.HashSet<>(globalMaskedFields);
        combined.addAll(additionalFields.stream().map(String::toLowerCase).collect(Collectors.toSet()));
        return new FieldMaskingEnricher(List.copyOf(combined), maskValue, objectMapper);
    }
}
