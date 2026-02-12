package io.github.rylxes.audit.autoconfigure;

import io.github.rylxes.audit.model.AuditAction;
import io.github.rylxes.audit.model.AuditEvent;
import io.github.rylxes.audit.spi.AuditRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * REST controller for querying audit events.
 *
 * <p>
 * Endpoints are exposed under the configured base path (default: /api/audit).
 * </p>
 */
@RestController
@Slf4j
public class AuditTrailEndpoint {

    private final AuditRepository repository;
    private final String basePath;

    public AuditTrailEndpoint(AuditRepository repository, AuditTrailProperties props) {
        this.repository = repository;
        this.basePath = props.getEndpoints().getBasePath();
    }

    /**
     * List audit events with pagination and optional filters.
     */
    @GetMapping("${audit.trail.endpoints.base-path:/api/audit}")
    public Mono<ResponseEntity<List<AuditEvent>>> listEvents(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String logName,
            @RequestParam(required = false) String causerId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to) {

        if (action != null) {
            return repository.findByAction(AuditAction.valueOf(action.toUpperCase()))
                    .collectList()
                    .map(ResponseEntity::ok);
        }
        if (logName != null) {
            return repository.findByLogName(logName)
                    .collectList()
                    .map(ResponseEntity::ok);
        }
        if (causerId != null) {
            return repository.findByCauserId(causerId)
                    .collectList()
                    .map(ResponseEntity::ok);
        }
        if (from != null && to != null) {
            return repository.findByTimestampBetween(from, to)
                    .collectList()
                    .map(ResponseEntity::ok);
        }

        return repository.findAll(page, size)
                .collectList()
                .map(ResponseEntity::ok);
    }

    /**
     * Get events for a specific entity.
     */
    @GetMapping("${audit.trail.endpoints.base-path:/api/audit}/entity/{type}/{id}")
    public Mono<ResponseEntity<List<AuditEvent>>> getEntityEvents(
            @PathVariable String type,
            @PathVariable String id) {
        return repository.findBySubjectTypeAndSubjectId(type, id)
                .collectList()
                .map(ResponseEntity::ok);
    }

    /**
     * Get events by causer (user).
     */
    @GetMapping("${audit.trail.endpoints.base-path:/api/audit}/user/{userId}")
    public Mono<ResponseEntity<List<AuditEvent>>> getUserEvents(@PathVariable String userId) {
        return repository.findByCauserId(userId)
                .collectList()
                .map(ResponseEntity::ok);
    }

    /**
     * Get events in a batch.
     */
    @GetMapping("${audit.trail.endpoints.base-path:/api/audit}/batch/{batchUuid}")
    public Mono<ResponseEntity<List<AuditEvent>>> getBatchEvents(@PathVariable String batchUuid) {
        return repository.findByBatchUuid(batchUuid)
                .collectList()
                .map(ResponseEntity::ok);
    }

    /**
     * Get summary statistics.
     */
    @GetMapping("${audit.trail.endpoints.base-path:/api/audit}/stats")
    public Mono<ResponseEntity<Map<String, Object>>> getStats() {
        return repository.count()
                .map(count -> ResponseEntity.ok(Map.of(
                        "totalEvents", (Object) count,
                        "timestamp", Instant.now().toString())));
    }
}
