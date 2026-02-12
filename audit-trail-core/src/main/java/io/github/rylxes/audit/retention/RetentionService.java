package io.github.rylxes.audit.retention;

import io.github.rylxes.audit.spi.AuditRepository;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.time.Instant;

/**
 * Scheduled service that deletes audit events older than the configured
 * retention period.
 */
@Slf4j
public class RetentionService {

    private final AuditRepository repository;
    private final Duration maxAge;

    public RetentionService(AuditRepository repository, Duration maxAge) {
        this.repository = repository;
        this.maxAge = maxAge;
    }

    /**
     * Execute cleanup — delete events older than maxAge.
     */
    public void cleanup() {
        Instant cutoff = Instant.now().minus(maxAge);
        log.info("Running audit retention cleanup — deleting events before {}", cutoff);

        repository.deleteByTimestampBefore(cutoff)
                .subscribe(
                        count -> log.info("Audit retention cleanup complete — deleted {} events", count),
                        error -> log.error("Audit retention cleanup failed", error));
    }

    public Duration getMaxAge() {
        return maxAge;
    }
}
