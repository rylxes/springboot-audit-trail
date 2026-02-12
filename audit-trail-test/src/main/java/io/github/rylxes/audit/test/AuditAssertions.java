package io.github.rylxes.audit.test;

import io.github.rylxes.audit.model.AuditAction;
import io.github.rylxes.audit.model.AuditEvent;
import org.assertj.core.api.Assertions;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Fluent assertions for audit events in tests.
 *
 * <pre>{@code
 * AuditAssertions.forRepo(repository)
 *         .hasEventCount(3)
 *         .hasEvent(AuditAction.CREATE, "Order", "123")
 *         .hasNoEvent(AuditAction.DELETE, "Order", "123");
 * }</pre>
 */
public class AuditAssertions {

    private final InMemoryAuditRepository repository;

    private AuditAssertions(InMemoryAuditRepository repository) {
        this.repository = repository;
    }

    public static AuditAssertions forRepo(InMemoryAuditRepository repository) {
        return new AuditAssertions(repository);
    }

    public AuditAssertions hasEventCount(int expected) {
        Assertions.assertThat(repository.size())
                .as("Expected %d audit events", expected)
                .isEqualTo(expected);
        return this;
    }

    public AuditAssertions hasAtLeastEvents(int minimum) {
        Assertions.assertThat(repository.size())
                .as("Expected at least %d audit events", minimum)
                .isGreaterThanOrEqualTo(minimum);
        return this;
    }

    public AuditAssertions hasEvent(AuditAction action, String subjectType, String subjectId) {
        List<AuditEvent> matching = repository.getAllEvents().stream()
                .filter(e -> action.equals(e.getAction())
                        && subjectType.equals(e.getSubjectType())
                        && subjectId.equals(e.getSubjectId()))
                .collect(Collectors.toList());
        Assertions.assertThat(matching)
                .as("Expected audit event: action=%s, subjectType=%s, subjectId=%s", action, subjectType, subjectId)
                .isNotEmpty();
        return this;
    }

    public AuditAssertions hasNoEvent(AuditAction action, String subjectType, String subjectId) {
        List<AuditEvent> matching = repository.getAllEvents().stream()
                .filter(e -> action.equals(e.getAction())
                        && subjectType.equals(e.getSubjectType())
                        && subjectId.equals(e.getSubjectId()))
                .collect(Collectors.toList());
        Assertions.assertThat(matching)
                .as("Expected NO audit event: action=%s, subjectType=%s, subjectId=%s", action, subjectType, subjectId)
                .isEmpty();
        return this;
    }

    public AuditAssertions hasEventWithDescription(String descriptionContains) {
        List<AuditEvent> matching = repository.getAllEvents().stream()
                .filter(e -> e.getDescription() != null && e.getDescription().contains(descriptionContains))
                .collect(Collectors.toList());
        Assertions.assertThat(matching)
                .as("Expected audit event with description containing '%s'", descriptionContains)
                .isNotEmpty();
        return this;
    }

    public AuditAssertions hasEventInBatch(String batchUuid) {
        List<AuditEvent> matching = repository.getAllEvents().stream()
                .filter(e -> batchUuid.equals(e.getBatchUuid()))
                .collect(Collectors.toList());
        Assertions.assertThat(matching)
                .as("Expected audit events in batch %s", batchUuid)
                .isNotEmpty();
        return this;
    }

    public AuditAssertions hasNoMaskedValue(String fieldValue) {
        for (AuditEvent event : repository.getAllEvents()) {
            if (event.getOldValues() != null) {
                Assertions.assertThat(event.getOldValues()).doesNotContain(fieldValue);
            }
            if (event.getNewValues() != null) {
                Assertions.assertThat(event.getNewValues()).doesNotContain(fieldValue);
            }
        }
        return this;
    }

    public List<AuditEvent> getEvents() {
        return repository.getAllEvents();
    }
}
