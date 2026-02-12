package io.github.rylxes.audit.enricher;

import io.github.rylxes.audit.model.AuditEvent;
import reactor.core.publisher.Mono;

/**
 * Functional interface for enriching audit events before persistence.
 *
 * <p>
 * Enrichers are applied in order and can add trace IDs, mask fields,
 * add metadata, etc.
 * </p>
 *
 * <pre>{@code
 * AuditEventEnricher addRegion = event -> Mono.just(event.toBuilder()
 *         .properties("{\"region\": \"us-east-1\"}")
 *         .build());
 * }</pre>
 */
@FunctionalInterface
public interface AuditEventEnricher {

    /**
     * Enrich an audit event. Return the (possibly modified) event.
     */
    Mono<AuditEvent> enrich(AuditEvent event);

    /**
     * Order of this enricher. Lower values run first. Default: 0.
     */
    default int getOrder() {
        return 0;
    }
}
