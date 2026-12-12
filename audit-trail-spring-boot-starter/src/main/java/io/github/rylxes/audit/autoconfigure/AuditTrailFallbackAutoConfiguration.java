package io.github.rylxes.audit.autoconfigure;

import io.github.rylxes.audit.spi.AuditRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * Fallback auto-configuration that provides an in-memory {@link AuditRepository}
 * when no persistence adapter (JDBC, R2DBC, MongoDB) is available.
 *
 * <p>Runs after {@link AuditTrailAutoConfiguration} to ensure all persistence
 * adapters have had a chance to register their beans first.</p>
 */
@AutoConfiguration(after = AuditTrailAutoConfiguration.class)
@ConditionalOnProperty(prefix = "audit.trail", name = "enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnMissingBean(AuditRepository.class)
@Slf4j
public class AuditTrailFallbackAutoConfiguration {

    @Bean
    AuditRepository inMemoryAuditRepository() {
        log.warn("No audit persistence adapter found — using in-memory storage (not recommended for production)");
        return new io.github.rylxes.audit.test.InMemoryAuditRepository();
    }
}
