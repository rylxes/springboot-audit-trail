package io.github.rylxes.audit.util;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.github.rylxes.audit.annotation.SensitiveField;
import lombok.extern.slf4j.Slf4j;

import java.lang.reflect.Field;
import java.util.*;

/**
 * Utility for computing JSON diffs between old and new entity states,
 * and for serializing entities to JSON with sensitive field handling.
 */
@Slf4j
public final class DiffUtil {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };
    private static final ObjectMapper DEFAULT_MAPPER = createDefaultMapper();

    private DiffUtil() {
    }

    private static ObjectMapper createDefaultMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        mapper.setSerializationInclusion(JsonInclude.Include.NON_NULL);
        return mapper;
    }

    /**
     * Serialize an entity to JSON, masking fields annotated with
     * {@link SensitiveField}.
     */
    public static String toJson(Object entity, ObjectMapper mapper) {
        if (entity == null)
            return null;
        if (entity instanceof String)
            return (String) entity;
        try {
            ObjectMapper om = mapper != null ? mapper : DEFAULT_MAPPER;
            Map<String, Object> map = om.convertValue(entity, MAP_TYPE);
            maskSensitiveFields(entity.getClass(), map);
            return om.writeValueAsString(map);
        } catch (Exception e) {
            log.warn("Failed to serialize entity to JSON: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Serialize an entity to JSON using the default ObjectMapper.
     */
    public static String toJson(Object entity) {
        return toJson(entity, null);
    }

    /**
     * Compute a diff between old and new JSON values.
     * Returns a JSON object with only changed fields, showing old→new values.
     */
    public static String computeDiff(String oldJson, String newJson, ObjectMapper mapper) {
        if (oldJson == null || newJson == null)
            return null;
        try {
            ObjectMapper om = mapper != null ? mapper : DEFAULT_MAPPER;
            Map<String, Object> oldMap = om.readValue(oldJson, MAP_TYPE);
            Map<String, Object> newMap = om.readValue(newJson, MAP_TYPE);
            Map<String, Object> diff = computeMapDiff(oldMap, newMap);
            return diff.isEmpty() ? null : om.writeValueAsString(diff);
        } catch (Exception e) {
            log.warn("Failed to compute diff: {}", e.getMessage());
            return null;
        }
    }

    public static String computeDiff(String oldJson, String newJson) {
        return computeDiff(oldJson, newJson, null);
    }

    /**
     * Filter a map to only include specific fields.
     */
    public static String filterFields(String json, String[] fields, ObjectMapper mapper) {
        if (json == null || fields == null || fields.length == 0)
            return json;
        try {
            ObjectMapper om = mapper != null ? mapper : DEFAULT_MAPPER;
            Map<String, Object> map = om.readValue(json, MAP_TYPE);
            Set<String> allowed = new HashSet<>(Arrays.asList(fields));
            map.keySet().retainAll(allowed);
            return om.writeValueAsString(map);
        } catch (Exception e) {
            return json;
        }
    }

    /**
     * Remove specific fields from a JSON map.
     */
    public static String removeFields(String json, String[] fields, ObjectMapper mapper) {
        if (json == null || fields == null || fields.length == 0)
            return json;
        try {
            ObjectMapper om = mapper != null ? mapper : DEFAULT_MAPPER;
            Map<String, Object> map = om.readValue(json, MAP_TYPE);
            for (String field : fields) {
                map.remove(field);
            }
            return om.writeValueAsString(map);
        } catch (Exception e) {
            return json;
        }
    }

    private static Map<String, Object> computeMapDiff(Map<String, Object> oldMap, Map<String, Object> newMap) {
        Map<String, Object> diff = new LinkedHashMap<>();

        Set<String> allKeys = new LinkedHashSet<>();
        allKeys.addAll(oldMap.keySet());
        allKeys.addAll(newMap.keySet());

        for (String key : allKeys) {
            Object oldVal = oldMap.get(key);
            Object newVal = newMap.get(key);

            if (!Objects.equals(oldVal, newVal)) {
                Map<String, Object> change = new LinkedHashMap<>();
                change.put("old", oldVal);
                change.put("new", newVal);
                diff.put(key, change);
            }
        }

        return diff;
    }

    private static void maskSensitiveFields(Class<?> clazz, Map<String, Object> map) {
        for (Field field : getAllFields(clazz)) {
            SensitiveField annotation = field.getAnnotation(SensitiveField.class);
            if (annotation != null && map.containsKey(field.getName())) {
                map.put(field.getName(), annotation.mask());
            }
        }
    }

    private static List<Field> getAllFields(Class<?> clazz) {
        List<Field> fields = new ArrayList<>();
        Class<?> current = clazz;
        while (current != null && current != Object.class) {
            fields.addAll(Arrays.asList(current.getDeclaredFields()));
            current = current.getSuperclass();
        }
        return fields;
    }
}
