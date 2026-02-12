package io.github.rylxes.audit.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonPOJOBuilder;
import lombok.Builder;
import lombok.Getter;
import lombok.ToString;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Immutable audit event record. Use {@link AuditEvent#builder()} to construct.
 *
 * <p>
 * Captures who did what, to which entity, when, and the before/after state.
 * </p>
 */
@Getter
@ToString
@Builder(toBuilder = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonDeserialize(builder = AuditEvent.AuditEventBuilder.class)
public class AuditEvent {

    /** Unique identifier for this audit event. */
    @Builder.Default
    private final String id = UUID.randomUUID().toString();

    /** Named log channel (e.g., "default", "payments", "auth"). */
    @Builder.Default
    private final String logName = "default";

    /** Human-readable description of what happened. */
    private final String description;

    /** The type of action performed. */
    private final AuditAction action;

    // --- Subject (what was acted upon) ---

    /** Fully qualified class name or type label of the subject entity. */
    private final String subjectType;

    /** ID of the subject entity. */
    private final String subjectId;

    // --- Causer (who performed the action) ---

    /** Type of the causer (e.g., "User", "System"). */
    private final String causerType;

    /** ID of the causer. */
    private final String causerId;

    /** Display name of the causer. */
    private final String causerName;

    // --- Change tracking ---

    /** JSON representation of the entity's previous state. */
    private final String oldValues;

    /** JSON representation of the entity's new state. */
    private final String newValues;

    /** JSON representation of the diff between old and new. */
    private final String diff;

    /** Custom properties / metadata as JSON. */
    private final String properties;

    // --- Batch ---

    /** Batch UUID for grouping related audit events. */
    private final String batchUuid;

    // --- HTTP context ---

    /** Client IP address. */
    private final String ipAddress;

    /** Client user agent string. */
    private final String userAgent;

    /** HTTP method (GET, POST, etc.). */
    private final String httpMethod;

    /** HTTP request URI. */
    private final String httpUri;

    /** HTTP response status code. */
    private final Integer httpStatus;

    /** Execution duration in milliseconds. */
    private final Long duration;

    // --- Tracing ---

    /** Distributed trace ID. */
    private final String traceId;

    /** Distributed span ID. */
    private final String spanId;

    // --- Timestamp ---

    /** When the event occurred. */
    @Builder.Default
    private final Instant timestamp = Instant.now();

    @JsonPOJOBuilder(withPrefix = "")
    public static class AuditEventBuilder {
    }
}
