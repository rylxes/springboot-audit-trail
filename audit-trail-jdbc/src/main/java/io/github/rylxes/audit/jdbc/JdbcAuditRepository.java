package io.github.rylxes.audit.jdbc;

import io.github.rylxes.audit.model.AuditAction;
import io.github.rylxes.audit.model.AuditEvent;
import io.github.rylxes.audit.spi.AuditRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

/**
 * JDBC-based {@link AuditRepository} implementation.
 *
 * <p>
 * Wraps blocking JDBC calls in
 * {@code Mono.fromCallable(...).subscribeOn(Schedulers.boundedElastic())}
 * to maintain the reactive SPI contract. Works with MySQL, PostgreSQL, H2, etc.
 * </p>
 */
@Slf4j
public class JdbcAuditRepository implements AuditRepository {

    private final JdbcTemplate jdbcTemplate;
    private final String tableName;

    public JdbcAuditRepository(JdbcTemplate jdbcTemplate, String tableName) {
        this.jdbcTemplate = jdbcTemplate;
        this.tableName = tableName != null ? tableName : "audit_events";
    }

    @Override
    public Mono<AuditEvent> save(AuditEvent event) {
        return Mono.fromCallable(() -> {
            jdbcTemplate.update(
                    "INSERT INTO " + tableName + " (id, log_name, description, action, " +
                            "subject_type, subject_id, causer_type, causer_id, causer_name, " +
                            "old_values, new_values, diff, properties, batch_uuid, " +
                            "ip_address, user_agent, http_method, http_uri, http_status, " +
                            "duration, trace_id, span_id, timestamp) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    event.getId(), event.getLogName(), event.getDescription(),
                    event.getAction() != null ? event.getAction().name() : null,
                    event.getSubjectType(), event.getSubjectId(),
                    event.getCauserType(), event.getCauserId(), event.getCauserName(),
                    event.getOldValues(), event.getNewValues(), event.getDiff(),
                    event.getProperties(), event.getBatchUuid(),
                    event.getIpAddress(), event.getUserAgent(),
                    event.getHttpMethod(), event.getHttpUri(), event.getHttpStatus(),
                    event.getDuration(), event.getTraceId(), event.getSpanId(),
                    Timestamp.from(event.getTimestamp()));
            return event;
        }).subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Flux<AuditEvent> findBySubjectTypeAndSubjectId(String subjectType, String subjectId) {
        return queryFlux(
                "SELECT * FROM " + tableName + " WHERE subject_type = ? AND subject_id = ? ORDER BY timestamp DESC",
                subjectType, subjectId);
    }

    @Override
    public Flux<AuditEvent> findByCauserId(String causerId) {
        return queryFlux("SELECT * FROM " + tableName + " WHERE causer_id = ? ORDER BY timestamp DESC", causerId);
    }

    @Override
    public Flux<AuditEvent> findByLogName(String logName) {
        return queryFlux("SELECT * FROM " + tableName + " WHERE log_name = ? ORDER BY timestamp DESC", logName);
    }

    @Override
    public Flux<AuditEvent> findByBatchUuid(String batchUuid) {
        return queryFlux("SELECT * FROM " + tableName + " WHERE batch_uuid = ? ORDER BY timestamp ASC", batchUuid);
    }

    @Override
    public Flux<AuditEvent> findByAction(AuditAction action) {
        return queryFlux("SELECT * FROM " + tableName + " WHERE action = ? ORDER BY timestamp DESC",
                action.name());
    }

    @Override
    public Flux<AuditEvent> findByTimestampBetween(Instant from, Instant to) {
        return queryFlux("SELECT * FROM " + tableName + " WHERE timestamp BETWEEN ? AND ? ORDER BY timestamp DESC",
                Timestamp.from(from), Timestamp.from(to));
    }

    @Override
    public Flux<AuditEvent> findAll(int page, int size) {
        int offset = page * size;
        return queryFlux("SELECT * FROM " + tableName + " ORDER BY timestamp DESC LIMIT ? OFFSET ?",
                size, offset);
    }

    @Override
    public Mono<Long> count() {
        return Mono.fromCallable(() -> {
            Long result = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + tableName, Long.class);
            return result != null ? result : 0L;
        }).subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Mono<Long> deleteByTimestampBefore(Instant before) {
        return Mono.fromCallable(() -> {
            int deleted = jdbcTemplate.update(
                    "DELETE FROM " + tableName + " WHERE timestamp < ?",
                    Timestamp.from(before));
            return (long) deleted;
        }).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * Create the audit events table if it doesn't exist.
     */
    public void createSchemaIfNotExists() {
        jdbcTemplate.execute(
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
                        ")");

        // Create indexes
        try {
            jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_" + tableName + "_subject ON " +
                    tableName + " (subject_type, subject_id)");
            jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_" + tableName + "_causer ON " +
                    tableName + " (causer_id)");
            jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_" + tableName + "_timestamp ON " +
                    tableName + " (timestamp)");
            jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_" + tableName + "_batch ON " +
                    tableName + " (batch_uuid)");
            jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_" + tableName + "_log_name ON " +
                    tableName + " (log_name)");
        } catch (Exception e) {
            log.debug("Index creation skipped (may already exist): {}", e.getMessage());
        }
    }

    private Flux<AuditEvent> queryFlux(String sql, Object... args) {
        return Mono.fromCallable(() -> jdbcTemplate.query(sql, new AuditEventRowMapper(), args))
                .flatMapMany(Flux::fromIterable)
                .subscribeOn(Schedulers.boundedElastic());
    }

    private static class AuditEventRowMapper implements RowMapper<AuditEvent> {
        @Override
        public AuditEvent mapRow(ResultSet rs, int rowNum) throws SQLException {
            return AuditEvent.builder()
                    .id(rs.getString("id"))
                    .logName(rs.getString("log_name"))
                    .description(rs.getString("description"))
                    .action(rs.getString("action") != null ? AuditAction.valueOf(rs.getString("action")) : null)
                    .subjectType(rs.getString("subject_type"))
                    .subjectId(rs.getString("subject_id"))
                    .causerType(rs.getString("causer_type"))
                    .causerId(rs.getString("causer_id"))
                    .causerName(rs.getString("causer_name"))
                    .oldValues(rs.getString("old_values"))
                    .newValues(rs.getString("new_values"))
                    .diff(rs.getString("diff"))
                    .properties(rs.getString("properties"))
                    .batchUuid(rs.getString("batch_uuid"))
                    .ipAddress(rs.getString("ip_address"))
                    .userAgent(rs.getString("user_agent"))
                    .httpMethod(rs.getString("http_method"))
                    .httpUri(rs.getString("http_uri"))
                    .httpStatus(rs.getObject("http_status") != null ? rs.getInt("http_status") : null)
                    .duration(rs.getObject("duration") != null ? rs.getLong("duration") : null)
                    .traceId(rs.getString("trace_id"))
                    .spanId(rs.getString("span_id"))
                    .timestamp(rs.getTimestamp("timestamp").toInstant())
                    .build();
        }
    }
}
