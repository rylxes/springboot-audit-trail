# Creating a Custom Repository Adapter

Implement the `AuditRepository` interface to add support for any data store.

## Step 1: Implement AuditRepository

```java
package com.example.audit;

import io.github.rylxes.audit.model.AuditAction;
import io.github.rylxes.audit.model.AuditEvent;
import io.github.rylxes.audit.spi.AuditRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Instant;

public class ElasticsearchAuditRepository implements AuditRepository {

    private final ElasticsearchClient client;

    public ElasticsearchAuditRepository(ElasticsearchClient client) {
        this.client = client;
    }

    @Override
    public Mono<AuditEvent> save(AuditEvent event) {
        return Mono.fromCallable(() -> {
            client.index(event);  // Your Elasticsearch logic
            return event;
        }).subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Flux<AuditEvent> findBySubjectTypeAndSubjectId(String subjectType, String subjectId) {
        // Implement query...
    }

    // ... implement remaining methods
}
```

## Step 2: Register as a Spring Bean

```java
@Configuration
public class AuditConfig {

    @Bean
    public AuditRepository auditRepository(ElasticsearchClient client) {
        return new ElasticsearchAuditRepository(client);
    }
}
```

The auto-configuration will detect your custom `AuditRepository` bean (via `@ConditionalOnMissingBean`)
and skip registering any default adapter.

## Guidelines

- **Reactive contract**: All methods must return `Mono` or `Flux`.
  For blocking I/O, wrap with `Mono.fromCallable(...).subscribeOn(Schedulers.boundedElastic())`.
- **Error handling**: Let exceptions propagate — `AuditService` handles errors gracefully.
- **Ordering**: `findAll` should default to descending timestamp order.
- **Batch queries**: `findByBatchUuid` should use ascending timestamp order.
