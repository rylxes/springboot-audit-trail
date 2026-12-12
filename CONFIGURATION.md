# Configuration Reference

All properties are prefixed with `audit.trail`.

## Complete Property Reference

| Property | Type | Default | Description |
|----------|------|---------|-------------|
| `enabled` | `boolean` | `true` | Enable/disable entire audit trail |
| `default-log-name` | `String` | `"default"` | Default log channel name |
| **Async Pipeline** | | | |
| `async.buffer-size` | `int` | `256` | Reactor Sink buffer size |
| **Web Filter** | | | |
| `web-filter.enabled` | `boolean` | `true` | Enable HTTP request logging |
| `web-filter.include-patterns` | `List<String>` | `["/**"]` | URL glob patterns to include |
| `web-filter.exclude-patterns` | `List<String>` | `["/actuator/**", "/health"]` | URL glob patterns to exclude |
| **Field Masking** | | | |
| `masking.fields` | `List<String>` | `["password", "ssn", "creditCard", "token", "secret"]` | Field names to mask globally |
| `masking.mask-value` | `String` | `"***MASKED***"` | Replacement mask value |
| **Retention** | | | |
| `retention.enabled` | `boolean` | `false` | Enable scheduled cleanup |
| `retention.max-age` | `Duration` | `P1Y` | Max event age (ISO-8601) |
| `retention.cron` | `String` | `"0 0 2 * * ?"` | Cleanup schedule |
| **JDBC** | | | |
| `jdbc.table-name` | `String` | `"audit_events"` | Database table name |
| `jdbc.auto-create-schema` | `boolean` | `true` | Auto-create table on startup |
| **R2DBC** | | | |
| `r2dbc.table-name` | `String` | `"audit_events"` | Database table name |
| `r2dbc.auto-create-schema` | `boolean` | `true` | Auto-create table on startup |
| **MongoDB** | | | |
| `mongodb.collection-name` | `String` | `"audit_events"` | Collection name |
| **REST Endpoints** | | | |
| `endpoints.enabled` | `boolean` | `true` | Enable REST API |
| `endpoints.base-path` | `String` | `"/api/audit"` | API base path |

## Duration Format (ISO-8601)

- `PT30M` — 30 minutes
- `PT1H` — 1 hour
- `P7D` — 7 days
- `P30D` — 30 days
- `P1Y` — 1 year

## Adapter Auto-Detection

The starter auto-detects adapters in this order:

1. **JDBC** — if a `JdbcTemplate` bean is available and `audit-trail-jdbc` is on the classpath
2. **R2DBC** — if `DatabaseClient` and `audit-trail-r2dbc` are on the classpath
3. **MongoDB** — if `ReactiveMongoTemplate` and `audit-trail-mongodb` are on the classpath
4. **In-Memory** — fallback (not for production)

To override, define a custom `AuditRepository` bean.

The web and JPA integrations work the same way: the servlet filter and aspect need
`audit-trail-servlet`, the WebFlux filter and aspect need `audit-trail-webflux`, and the JPA
entity listener needs `audit-trail-jpa`. An integration whose module is missing is skipped,
even when the matching Spring or Jakarta API is on the classpath.

## Disabling Features

```yaml
# Disable the entire library
audit.trail.enabled: false

# Disable just the HTTP filter
audit.trail.web-filter.enabled: false

# Disable REST endpoints
audit.trail.endpoints.enabled: false

# Disable retention
audit.trail.retention.enabled: false
```
