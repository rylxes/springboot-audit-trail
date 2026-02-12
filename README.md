# Audit Trail — Spring Boot Starter

**Reactive, Asynchronous, Database-Agnostic Audit Trail for Spring Boot 3.x**

[![Java 17+](https://img.shields.io/badge/Java-17%2B-blue)](https://adoptium.net/)
[![Spring Boot 3.x](https://img.shields.io/badge/Spring%20Boot-3.x-brightgreen)](https://spring.io/projects/spring-boot)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

A library inspired by Laravel's [Activity Log](https://github.com/spatie/laravel-activitylog) that provides a fluent, annotation-driven API for comprehensive audit trail logging in Spring Boot applications.

## ✨ Features

- **Fluent API** — `activity().on(entity).by(user).log("description")`
- **Automatic JPA Entity Auditing** — `@AuditedEntity` annotation captures CREATE/UPDATE/DELETE with diffs
- **Method-Level AOP** — `@Auditable` annotation for automatic method-level logging
- **HTTP Request Logging** — Auto-captures request/response metadata via filters
- **Reactive + Servlet Support** — Works with both WebFlux and Spring MVC
- **Database Agnostic**: JDBC, R2DBC, and MongoDB adapters (auto-detected)
- **Async Pipeline** — Reactor Sinks for fire-and-forget, non-blocking audit event processing
- **Sensitive Field Masking** — `@SensitiveField` annotation + global config
- **Batch Grouping** — Group related operations under a single batch UUID
- **Configurable Retention** — Scheduled cleanup of old audit events
- **REST API** — Query audit events via REST endpoints
- **Distributed Tracing** — Automatic Micrometer Tracing context propagation
- **Zero Config** — Works out of the box with sensible defaults

## 🚀 Quick Start

### 1. Add Dependency

**Gradle:**
```groovy
implementation 'com.rylxes:audit-trail-spring-boot-starter:1.0.0'

// Pick your persistence adapter:
implementation 'com.rylxes:audit-trail-jdbc:1.0.0'       // JDBC (MySQL, PostgreSQL, H2)
// OR
implementation 'com.rylxes:audit-trail-r2dbc:1.0.0'      // R2DBC (reactive)
// OR
implementation 'com.rylxes:audit-trail-mongodb:1.0.0'     // MongoDB (reactive)

// Optional: JPA auto-auditing
implementation 'com.rylxes:audit-trail-jpa:1.0.0'
```

**Maven:**
```xml
<dependency>
    <groupId>com.rylxes</groupId>
    <artifactId>audit-trail-spring-boot-starter</artifactId>
    <version>1.0.0</version>
</dependency>
<dependency>
    <groupId>com.rylxes</groupId>
    <artifactId>audit-trail-jdbc</artifactId>
    <version>1.0.0</version>
</dependency>
```

### 2. Use the Fluent API

```java
@Service
public class OrderService {

    private final ActivityLogger activity;

    public OrderService(ActivityLogger activity) {
        this.activity = activity;
    }

    public Order createOrder(Order order) {
        Order saved = orderRepository.save(order);

        activity.activity()
            .on(saved)
            .event(AuditAction.CREATE)
            .withProperties(Map.of("channel", "web", "total", order.getTotal()))
            .log("New order created");

        return saved;
    }

    public Order updateOrder(Long id, OrderDto dto) {
        Order before = orderRepository.findById(id).orElseThrow();
        Order after = applyChanges(before, dto);

        activity.activity("orders")    // Named log channel
            .on(after)
            .withOldValues(before)
            .withNewValues(after)
            .event(AuditAction.UPDATE)
            .log("Order was updated");

        return orderRepository.save(after);
    }
}
```

### 3. Auto-Audit JPA Entities

```java
@AuditedEntity(
    logName = "users",
    events = {AuditAction.CREATE, AuditAction.UPDATE, AuditAction.DELETE},
    ignoredFields = {"updatedAt", "lastLoginAt"}
)
@EntityListeners(AuditEntityListener.class)
@Entity
public class User {
    @Id
    @GeneratedValue
    private Long id;

    private String name;
    private String email;

    @SensitiveField
    private String password;

    @SensitiveField(mask = "****-****-****-")
    private String creditCard;
}
```

### 4. Method-Level AOP Auditing

```java
@Auditable(
    action = AuditAction.UPDATE,
    entityType = "Order",
    entityIdExpression = "#orderId",
    maskedFields = {"cardNumber"}
)
public Mono<Order> processPayment(Long orderId, PaymentDto dto) {
    // Automatically audited
}
```

### 5. Batch Grouping

```java
AuditBatch.withinBatch(() -> {
    orderService.create(order);
    paymentService.charge(payment);
    inventoryService.deduct(items);
    // All events share the same batch UUID
});
```

### 6. On-Demand Toggle

```java
AuditToggle.withoutLogging(() -> {
    // Bulk import without generating audit events
    bulkImportService.run(data);
});
```

## ⚙️ Configuration

```yaml
audit.trail:
  enabled: true
  default-log-name: default

  async:
    buffer-size: 256

  web-filter:
    enabled: true
    include-patterns: ["/**"]
    exclude-patterns: ["/actuator/**", "/health"]

  masking:
    fields: ["password", "ssn", "creditCard", "token", "secret"]
    mask-value: "***MASKED***"

  retention:
    enabled: true
    max-age: P1Y          # 1 year (ISO-8601 duration)
    cron: "0 0 2 * * ?"   # Daily at 2 AM

  jdbc:
    table-name: audit_events
    auto-create-schema: true

  endpoints:
    enabled: true
    base-path: /api/audit
```

See [CONFIGURATION.md](CONFIGURATION.md) for full reference.

## 📡 REST API

When `audit.trail.endpoints.enabled=true`, the following endpoints are available:

| Method | Path | Description |
|--------|------|-------------|
| `GET` | `/api/audit` | List events (paginated, filterable) |
| `GET` | `/api/audit/entity/{type}/{id}` | Events for an entity |
| `GET` | `/api/audit/user/{userId}` | Events by user |
| `GET` | `/api/audit/batch/{batchUuid}` | Events in a batch |
| `GET` | `/api/audit/stats` | Summary statistics |

**Query Parameters** for `/api/audit`:
- `page` (default: 0)
- `size` (default: 20)
- `action` — Filter by action (CREATE, UPDATE, DELETE, etc.)
- `logName` — Filter by log channel
- `causerId` — Filter by user
- `from` / `to` — Timestamp range filter

## 🧪 Testing

```groovy
testImplementation 'com.rylxes:audit-trail-test:1.0.0'
```

```java
@SpringBootTest
class OrderServiceTest {

    @Autowired InMemoryAuditRepository auditRepo;
    @Autowired OrderService orderService;

    @Test
    void shouldAuditOrderCreation() {
        orderService.createOrder(new Order());

        AuditAssertions.assertThat(auditRepo)
            .hasEventCount(1)
            .hasEvent(AuditAction.CREATE, "Order", "1")
            .hasNoMaskedValue("actual-password-value");
    }
}
```

## 🏗️ Custom Repository Adapter

See [CUSTOM_REPOSITORY.md](CUSTOM_REPOSITORY.md) for how to implement a custom persistence adapter.

## 📦 Modules

| Module | Description |
|--------|-------------|
| `audit-trail-core` | Models, SPI, fluent API, enrichers, batch, toggle |
| `audit-trail-webflux` | WebFlux filter + reactive AOP |
| `audit-trail-servlet` | Servlet filter + MVC AOP |
| `audit-trail-jpa` | JPA EntityListener auto-auditing |
| `audit-trail-jdbc` | JDBC persistence adapter |
| `audit-trail-r2dbc` | R2DBC (reactive) persistence adapter |
| `audit-trail-mongodb` | MongoDB (reactive) persistence adapter |
| `audit-trail-test` | In-memory repo + assertions |
| `audit-trail-spring-boot-starter` | Auto-config, properties, REST |

## License

MIT
