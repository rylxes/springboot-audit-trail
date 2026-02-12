package io.github.rylxes.audit.autoconfigure;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * Configuration properties for the Audit Trail library.
 *
 * <pre>{@code
 * audit.trail:
 *   enabled: true
 *   default-log-name: default
 *   async:
 *     buffer-size: 256
 *   web-filter:
 *     enabled: true
 *     include-patterns: ["/**"]
 *     exclude-patterns: ["/actuator/**"]
 *   masking:
 *     fields: ["password", "ssn", "token"]
 *     mask-value: "***MASKED***"
 *   retention:
 *     enabled: true
 *     max-age: P1Y
 *     cron: "0 0 2 * * ?"
 *   jdbc:
 *     table-name: audit_events
 *     auto-create-schema: true
 *   r2dbc:
 *     table-name: audit_events
 *     auto-create-schema: true
 *   mongodb:
 *     collection-name: audit_events
 *   endpoints:
 *     enabled: true
 *     base-path: /api/audit
 * }</pre>
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "audit.trail")
public class AuditTrailProperties {

    /** Enable/disable the entire audit trail. */
    private boolean enabled = true;

    /** Default log channel name. */
    private String defaultLogName = "default";

    /** Async pipeline configuration. */
    private Async async = new Async();

    /** HTTP filter configuration. */
    private WebFilter webFilter = new WebFilter();

    /** Field masking configuration. */
    private Masking masking = new Masking();

    /** Retention/cleanup configuration. */
    private Retention retention = new Retention();

    /** JDBC adapter configuration. */
    private Jdbc jdbc = new Jdbc();

    /** R2DBC adapter configuration. */
    private R2dbc r2dbc = new R2dbc();

    /** MongoDB adapter configuration. */
    private Mongodb mongodb = new Mongodb();

    /** REST endpoints configuration. */
    private Endpoints endpoints = new Endpoints();

    @Getter
    @Setter
    public static class Async {
        /** Buffer size for the reactive sink. */
        private int bufferSize = 256;
    }

    @Getter
    @Setter
    public static class WebFilter {
        /** Enable/disable HTTP audit filter. */
        private boolean enabled = true;
        /** URL patterns to include (glob). */
        private List<String> includePatterns = List.of("/**");
        /** URL patterns to exclude (glob). */
        private List<String> excludePatterns = List.of("/actuator/**", "/health");
    }

    @Getter
    @Setter
    public static class Masking {
        /** Global field names to mask. */
        private List<String> fields = List.of("password", "ssn", "creditCard", "token", "secret");
        /** Mask replacement value. */
        private String maskValue = "***MASKED***";
    }

    @Getter
    @Setter
    public static class Retention {
        /** Enable scheduled cleanup. */
        private boolean enabled = false;
        /** Maximum age of audit events (ISO-8601 duration). */
        private Duration maxAge = Duration.ofDays(365);
        /** Cron expression for cleanup schedule. */
        private String cron = "0 0 2 * * ?";
    }

    @Getter
    @Setter
    public static class Jdbc {
        /** Database table name. */
        private String tableName = "audit_events";
        /** Auto-create schema on startup. */
        private boolean autoCreateSchema = true;
    }

    @Getter
    @Setter
    public static class R2dbc {
        /** Database table name. */
        private String tableName = "audit_events";
        /** Auto-create schema on startup. */
        private boolean autoCreateSchema = true;
    }

    @Getter
    @Setter
    public static class Mongodb {
        /** MongoDB collection name. */
        private String collectionName = "audit_events";
    }

    @Getter
    @Setter
    public static class Endpoints {
        /** Enable REST API endpoints. */
        private boolean enabled = true;
        /** Base path for audit REST endpoints. */
        private String basePath = "/api/audit";
    }
}
