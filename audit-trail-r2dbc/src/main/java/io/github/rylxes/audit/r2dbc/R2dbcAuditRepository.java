package io.github.rylxes.audit.r2dbc;

import io.github.rylxes.audit.model.AuditAction;
import io.github.rylxes.audit.model.AuditEvent;
import io.github.rylxes.audit.spi.AuditRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.r2dbc.core.DatabaseClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * R2DBC-based {@link AuditRepository} implementation. Fully reactive.
 */
@Slf4j
public class R2dbcAuditRepository implements AuditRepository {

    private final DatabaseClient databaseClient;
    private final String tableName;

    public R2dbcAuditRepository(DatabaseClient databaseClient, String tableName) {
        this.databaseClient = databaseClient;
        this.tableName = tableName != null ? tableName : "audit_events";
    }

    @Override
    public Mono<AuditEvent> save(AuditEvent event) {
        return databaseClient.sql(
                "INSERT INTO " + tableName + " (id, log_name, description, action, " +
                        "subject_type, subject_id, causer_type, causer_id, causer_name, " +
                        "old_values, new_values, diff, properties, batch_uuid, " +
                        "ip_address, user_agent, http_method, http_uri, http_status, " +
                        "duration, trace_id, span_id, timestamp) " +
                        "VALUES (:id, :logName, :description, :action, " +
                        ":subjectType, :subjectId, :causerType, :causerId, :causerName, " +
                        ":oldValues, :newValues, :diff, :properties, :batchUuid, " +
                        ":ipAddress, :userAgent, :httpMethod, :httpUri, :httpStatus, " +
                        ":duration, :traceId, :spanId, :timestamp)")
                .bind("id", event.getId())
                .bind("logName", nvl(event.getLogName(), "default"))
                .bind("description", nvl(event.getDescription()))
                .bind("action", event.getAction() != null ? event.getAction().name() : null)
                .bind("subjectType", nvl(event.getSubjectType()))
                .bind("subjectId", nvl(event.getSubjectId()))
                .bind("causerType", nvl(event.getCauserType()))
                .bind("causerId", nvl(event.getCauserId()))
                .bind("causerName", nvl(event.getCauserName()))
                .bind("oldValues", nvl(event.getOldValues()))
                .bind("newValues", nvl(event.getNewValues()))
                .bind("diff", nvl(event.getDiff()))
                .bind("properties", nvl(event.getProperties()))
                .bind("batchUuid", nvl(event.getBatchUuid()))
                .bind("ipAddress", nvl(event.getIpAddress()))
                .bind("userAgent", nvl(event.getUserAgent()))
                .bind("httpMethod", nvl(event.getHttpMethod()))
                .bind("httpUri", nvl(event.getHttpUri()))
                .bind("httpStatus", event.getHttpStatus())
                .bind("duration", event.getDuration())
                .bind("traceId", nvl(event.getTraceId()))
                .bind("spanId", nvl(event.getSpanId()))
                .bind("timestamp", LocalDateTime.ofInstant(event.getTimestamp(), ZoneOffset.UTC))
                .then()
                .thenReturn(event);
    }

    @Override
    public Flux<AuditEvent> findBySubjectTypeAndSubjectId(String subjectType, String subjectId) {
        return databaseClient.sql("SELECT * FROM " + tableName +
                " WHERE subject_type = :subjectType AND subject_id = :subjectId ORDER BY timestamp DESC")
                .bind("subjectType", subjectType)
                .bind("subjectId", subjectId)
                .map(this::mapRow)
                .all();
    }

    @Override
    public Flux<AuditEvent> findByCauserId(String causerId) {
        return databaseClient.sql("SELECT * FROM " + tableName +
                " WHERE causer_id = :causerId ORDER BY timestamp DESC")
                .bind("causerId", causerId)
                .map(this::mapRow)
                .all();
    }

    @Override
    public Flux<AuditEvent> findByLogName(String logName) {
        return databaseClient.sql("SELECT * FROM " + tableName +
                " WHERE log_name = :logName ORDER BY timestamp DESC")
                .bind("logName", logName)
                .map(this::mapRow)
                .all();
    }

    @Override
    public Flux<AuditEvent> findByBatchUuid(String batchUuid) {
        return databaseClient.sql("SELECT * FROM " + tableName +
                " WHERE batch_uuid = :batchUuid ORDER BY timestamp ASC")
                .bind("batchUuid", batchUuid)
                .map(this::mapRow)
                .all();
    }

    @Override
    public Flux<AuditEvent> findByAction(AuditAction action) {
        return databaseClient.sql("SELECT * FROM " + tableName +
                " WHERE action = :action ORDER BY timestamp DESC")
                .bind("action", action.name())
                .map(this::mapRow)
                .all();
    }

    @Override
    public Flux<AuditEvent> findByTimestampBetween(Instant from, Instant to) {
        return databaseClient.sql("SELECT * FROM " + tableName +
                " WHERE timestamp BETWEEN :from AND :to ORDER BY timestamp DESC")
                .bind("from", LocalDateTime.ofInstant(from, ZoneOffset.UTC))
                .bind("to", LocalDateTime.ofInstant(to, ZoneOffset.UTC))
                .map(this::mapRow)
                .all();
    }

    @Override
    public Flux<AuditEvent> findAll(int page, int size) {
        return databaseClient.sql("SELECT * FROM " + tableName +
                " ORDER BY timestamp DESC LIMIT :limit OFFSET :offset")
                .bind("limit", size)
                .bind("offset", page * size)
                .map(this::mapRow)
                .all();
    }

    @Override
    public Mono<Long> count() {
        return databaseClient.sql("SELECT COUNT(*) AS cnt FROM " + tableName)
                .map(row -> row.get("cnt", Long.class))
                .one()
                .defaultIfEmpty(0L);
    }

    @Override
    public Mono<Long> deleteByTimestampBefore(Instant before) {
        return databaseClient.sql("DELETE FROM " + tableName + " WHERE timestamp < :before")
                .bind("before", LocalDateTime.ofInstant(before, ZoneOffset.UTC))
                .fetch()
                .rowsUpdated()
                .map(Long::valueOf);
    }

    /**
     * Create the schema if it doesn't exist.
     */
    public Mono<Void> createSchemaIfNotExists() {
        return databaseClient.sql(
                "CREATE TABLE IF NOT EXISTS " + tableName + " (" +
                        "id VARCHAR(36) PRIMARY KEY, " +
                        "log_name VARCHAR(255) DEFAULT 'default', " +
                        "description TEXT, " +
                        "action VARCHAR(50), " +
                        "subject_type VARCHAR(255), " +
                        "subject_id VARCHAR(255), " +
                        "causer_type VARCHAR(255), " +
                        "causer_id VARCHAR(255), " +
                        "causer_name VARCHAR(255), " +
                        "old_values TEXT, " +
                        "new_values TEXT, " +
                        "diff TEXT, " +
                        "properties TEXT, " +
                        "batch_uuid VARCHAR(36), " +
                        "ip_address VARCHAR(45), " +
                        "user_agent TEXT, " +
                        "http_method VARCHAR(10), " +
                        "http_uri TEXT, " +
                        "http_status INT, " +
                        "duration BIGINT, " +
                        "trace_id VARCHAR(64), " +
                        "span_id VARCHAR(64), " +
                        "timestamp TIMESTAMP NOT NULL" +
                        ")")
                .then();
    }

    private AuditEvent mapRow(io.r2dbc.spi.Readable row) {
        return AuditEvent.builder()
                .id(row.get("id", String.class))
                .logName(row.get("log_name", String.class))
                .description(row.get("description", String.class))
                .action(row.get("action", String.class) != null
                        ? AuditAction.valueOf(row.get("action", String.class))
                        : null)
                .subjectType(row.get("subject_type", String.class))
                .subjectId(row.get("subject_id", String.class))
                .causerType(row.get("causer_type", String.class))
                .causerId(row.get("causer_id", String.class))
                .causerName(row.get("causer_name", String.class))
                .oldValues(row.get("old_values", String.class))
                .newValues(row.get("new_values", String.class))
                .diff(row.get("diff", String.class))
                .properties(row.get("properties", String.class))
                .batchUuid(row.get("batch_uuid", String.class))
                .ipAddress(row.get("ip_address", String.class))
                .userAgent(row.get("user_agent", String.class))
                .httpMethod(row.get("http_method", String.class))
                .httpUri(row.get("http_uri", String.class))
                .httpStatus(row.get("http_status", Integer.class))
                .duration(row.get("duration", Long.class))
                .traceId(row.get("trace_id", String.class))
                .spanId(row.get("span_id", String.class))
                .timestamp(row.get("timestamp", LocalDateTime.class) != null
                        ? row.get("timestamp", LocalDateTime.class).toInstant(ZoneOffset.UTC)
                        : Instant.now())
                .build();
    }

    private Object nvl(Object value) {
        // R2DBC drivers don't accept null directly for bind — use empty string or
        // bindNull
        return value;
    }

    private String nvl(String value, String defaultValue) {
        return value != null ? value : defaultValue;
    }
}
