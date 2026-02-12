package io.github.rylxes.audit.spi;

import io.github.rylxes.audit.model.AuditAction;
import io.github.rylxes.audit.model.AuditEvent;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;

/**
 * Service Provider Interface for audit event persistence.
 *
 * <p>
 * Implement this interface to add support for a new database backend.
 * All methods return reactive types. For blocking implementations (e.g., JDBC),
 * wrap calls with
 * {@code Mono.fromCallable(...).subscribeOn(Schedulers.boundedElastic())}.
 * </p>
 */
public interface AuditRepository {

    /**
     * Persist a single audit event.
     */
    Mono<AuditEvent> save(AuditEvent event);

    /**
     * Find all events for a given subject (entity type + entity ID).
     */
    Flux<AuditEvent> findBySubjectTypeAndSubjectId(String subjectType, String subjectId);

    /**
     * Find all events caused by a specific user.
     */
    Flux<AuditEvent> findByCauserId(String causerId);

    /**
     * Find all events in a named log channel.
     */
    Flux<AuditEvent> findByLogName(String logName);

    /**
     * Find all events in a batch.
     */
    Flux<AuditEvent> findByBatchUuid(String batchUuid);

    /**
     * Find all events by action type.
     */
    Flux<AuditEvent> findByAction(AuditAction action);

    /**
     * Find events within a time range.
     */
    Flux<AuditEvent> findByTimestampBetween(Instant from, Instant to);

    /**
     * Find all events with pagination.
     */
    Flux<AuditEvent> findAll(int page, int size);

    /**
     * Count total audit events.
     */
    Mono<Long> count();

    /**
     * Delete events older than the specified timestamp. Returns count deleted.
     */
    Mono<Long> deleteByTimestampBefore(Instant before);
}
