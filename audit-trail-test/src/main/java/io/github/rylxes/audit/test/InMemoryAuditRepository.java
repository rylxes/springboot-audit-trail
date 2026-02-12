package io.github.rylxes.audit.test;

import io.github.rylxes.audit.model.AuditAction;
import io.github.rylxes.audit.model.AuditEvent;
import io.github.rylxes.audit.spi.AuditRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

/**
 * In-memory {@link AuditRepository} for testing purposes.
 */
public class InMemoryAuditRepository implements AuditRepository {

    private final CopyOnWriteArrayList<AuditEvent> events = new CopyOnWriteArrayList<>();

    @Override
    public Mono<AuditEvent> save(AuditEvent event) {
        events.add(event);
        return Mono.just(event);
    }

    @Override
    public Flux<AuditEvent> findBySubjectTypeAndSubjectId(String subjectType, String subjectId) {
        return Flux.fromIterable(events.stream()
                .filter(e -> subjectType.equals(e.getSubjectType()) && subjectId.equals(e.getSubjectId()))
                .sorted((a, b) -> b.getTimestamp().compareTo(a.getTimestamp()))
                .collect(Collectors.toList()));
    }

    @Override
    public Flux<AuditEvent> findByCauserId(String causerId) {
        return Flux.fromIterable(events.stream()
                .filter(e -> causerId.equals(e.getCauserId()))
                .sorted((a, b) -> b.getTimestamp().compareTo(a.getTimestamp()))
                .collect(Collectors.toList()));
    }

    @Override
    public Flux<AuditEvent> findByLogName(String logName) {
        return Flux.fromIterable(events.stream()
                .filter(e -> logName.equals(e.getLogName()))
                .sorted((a, b) -> b.getTimestamp().compareTo(a.getTimestamp()))
                .collect(Collectors.toList()));
    }

    @Override
    public Flux<AuditEvent> findByBatchUuid(String batchUuid) {
        return Flux.fromIterable(events.stream()
                .filter(e -> batchUuid.equals(e.getBatchUuid()))
                .sorted((a, b) -> a.getTimestamp().compareTo(b.getTimestamp()))
                .collect(Collectors.toList()));
    }

    @Override
    public Flux<AuditEvent> findByAction(AuditAction action) {
        return Flux.fromIterable(events.stream()
                .filter(e -> action.equals(e.getAction()))
                .sorted((a, b) -> b.getTimestamp().compareTo(a.getTimestamp()))
                .collect(Collectors.toList()));
    }

    @Override
    public Flux<AuditEvent> findByTimestampBetween(Instant from, Instant to) {
        return Flux.fromIterable(events.stream()
                .filter(e -> !e.getTimestamp().isBefore(from) && !e.getTimestamp().isAfter(to))
                .sorted((a, b) -> b.getTimestamp().compareTo(a.getTimestamp()))
                .collect(Collectors.toList()));
    }

    @Override
    public Flux<AuditEvent> findAll(int page, int size) {
        return Flux.fromIterable(events.stream()
                .sorted((a, b) -> b.getTimestamp().compareTo(a.getTimestamp()))
                .skip((long) page * size)
                .limit(size)
                .collect(Collectors.toList()));
    }

    @Override
    public Mono<Long> count() {
        return Mono.just((long) events.size());
    }

    @Override
    public Mono<Long> deleteByTimestampBefore(Instant before) {
        long countBefore = events.size();
        events.removeIf(e -> e.getTimestamp().isBefore(before));
        return Mono.just(countBefore - events.size());
    }

    // Test helpers
    public List<AuditEvent> getAllEvents() {
        return List.copyOf(events);
    }

    public void clear() {
        events.clear();
    }

    public int size() {
        return events.size();
    }
}
