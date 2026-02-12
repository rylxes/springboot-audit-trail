package io.github.rylxes.audit.service;

import io.github.rylxes.audit.AuditToggle;
import io.github.rylxes.audit.batch.AuditBatch;
import io.github.rylxes.audit.enricher.AuditEventEnricher;
import io.github.rylxes.audit.model.AuditEvent;
import io.github.rylxes.audit.spi.AuditRepository;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.core.scheduler.Schedulers;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.Comparator;
import java.util.List;

/**
 * Core audit service — processes audit events through an async reactive
 * pipeline.
 *
 * <p>
 * Events are submitted via {@link #record(AuditEvent)}, buffered in a
 * {@link Sinks.Many}, enriched, and persisted asynchronously.
 * </p>
 */
@Slf4j
public class AuditService {

    private final AuditRepository repository;
    private final List<AuditEventEnricher> enrichers;
    private final int bufferSize;
    private final Sinks.Many<AuditEvent> sink;
    private volatile boolean running = false;

    public AuditService(AuditRepository repository, List<AuditEventEnricher> enrichers, int bufferSize) {
        this.repository = repository;
        this.enrichers = enrichers != null
                ? enrichers.stream().sorted(Comparator.comparingInt(AuditEventEnricher::getOrder)).toList()
                : List.of();
        this.bufferSize = bufferSize > 0 ? bufferSize : 256;
        this.sink = Sinks.many().multicast().onBackpressureBuffer(this.bufferSize);
    }

    /**
     * Start the async processing pipeline.
     */
    @PostConstruct
    public void start() {
        if (running)
            return;
        running = true;

        sink.asFlux()
                .flatMap(this::enrichAndSave, 8) // concurrency of 8
                .subscribe(
                        saved -> log.debug("Audit event persisted: {} - {}", saved.getId(), saved.getDescription()),
                        error -> log.error("Fatal error in audit pipeline", error));

        log.info("Audit trail service started (buffer={}, enrichers={})", bufferSize, enrichers.size());
    }

    /**
     * Record an audit event. Fire-and-forget — never blocks the caller.
     *
     * @param event the audit event to record
     * @return empty Mono that completes immediately
     */
    public Mono<Void> record(AuditEvent event) {
        if (!AuditToggle.isEnabled()) {
            return Mono.empty();
        }

        // Attach batch UUID if active
        AuditEvent finalEvent = event;
        if (AuditBatch.isOpen() && event.getBatchUuid() == null) {
            finalEvent = event.toBuilder().batchUuid(AuditBatch.getUuid()).build();
        }

        Sinks.EmitResult result = sink.tryEmitNext(finalEvent);
        if (result.isFailure()) {
            log.warn("Failed to emit audit event (result={}): {}", result, event.getId());
        }

        return Mono.empty();
    }

    /**
     * Record an audit event synchronously (blocks until emit).
     * Convenience for non-reactive contexts.
     */
    public void recordSync(AuditEvent event) {
        record(event).subscribe();
    }

    /**
     * Apply enricher chain and persist.
     */
    private Mono<AuditEvent> enrichAndSave(AuditEvent event) {
        Mono<AuditEvent> pipeline = Mono.just(event);

        for (AuditEventEnricher enricher : enrichers) {
            pipeline = pipeline.flatMap(enricher::enrich);
        }

        return pipeline
                .flatMap(repository::save)
                .onErrorResume(error -> {
                    log.error("Failed to persist audit event {}: {}", event.getId(), error.getMessage());
                    return Mono.empty();
                })
                .subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * Query audit events directly from the repository.
     */
    public AuditRepository getRepository() {
        return repository;
    }

    @PreDestroy
    public void stop() {
        running = false;
        sink.tryEmitComplete();
        log.info("Audit trail service stopped");
    }
}
