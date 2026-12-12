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

1. **JDBC** — if `JdbcTemplate` bean is available
2. **R2DBC** — if `DatabaseClient` is on classpath
3. **MongoDB** — if `ReactiveMongoTemplate` is on classpath
4. **In-Memory** — fallback (not for production)

To override, define a custom `AuditRepository` bean.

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
