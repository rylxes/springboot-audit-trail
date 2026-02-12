package io.github.rylxes.audit.enricher;

import io.github.rylxes.audit.model.AuditEvent;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

/**
 * Enricher that adds distributed trace and span IDs from Micrometer Tracing.
 *
 * <p>
 * If Micrometer Tracing is not on the classpath, this enricher is a no-op.
 * </p>
 */
@Slf4j
public class TraceEnricher implements AuditEventEnricher {

    private final Object tracer; // io.micrometer.tracing.Tracer — kept as Object to avoid hard dependency

    public TraceEnricher(Object tracer) {
        this.tracer = tracer;
    }

    @Override
    public Mono<AuditEvent> enrich(AuditEvent event) {
        if (tracer == null) {
            return Mono.just(event);
        }

        try {
            // Use reflection to avoid compile-time dependency on micrometer-tracing
            var tracerClass = Class.forName("io.micrometer.tracing.Tracer");
            var currentSpanMethod = tracerClass.getMethod("currentSpan");
            Object currentSpan = currentSpanMethod.invoke(tracer);

            if (currentSpan != null) {
                var spanClass = Class.forName("io.micrometer.tracing.Span");
                var contextMethod = spanClass.getMethod("context");
                Object spanContext = contextMethod.invoke(currentSpan);

                if (spanContext != null) {
                    var spanContextClass = Class.forName("io.micrometer.tracing.TraceContext");
                    String traceId = (String) spanContextClass.getMethod("traceId").invoke(spanContext);
                    String spanId = (String) spanContextClass.getMethod("spanId").invoke(spanContext);

                    return Mono.just(event.toBuilder()
                            .traceId(traceId)
                            .spanId(spanId)
                            .build());
                }
            }
        } catch (ClassNotFoundException e) {
            // Micrometer not on classpath, skip
        } catch (Exception e) {
            log.debug("Could not extract trace context: {}", e.getMessage());
        }

        return Mono.just(event);
    }

    @Override
    public int getOrder() {
        return 50;
    }
}
