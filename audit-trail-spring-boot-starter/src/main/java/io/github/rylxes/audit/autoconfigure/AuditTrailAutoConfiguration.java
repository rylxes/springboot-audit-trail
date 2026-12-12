package io.github.rylxes.audit.autoconfigure;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.rylxes.audit.ActivityLogger;
import io.github.rylxes.audit.enricher.AuditEventEnricher;
import io.github.rylxes.audit.enricher.FieldMaskingEnricher;
import io.github.rylxes.audit.enricher.TraceEnricher;
import io.github.rylxes.audit.retention.RetentionService;
import io.github.rylxes.audit.resolver.CauserResolver;
import io.github.rylxes.audit.resolver.SpringSecurityCauserResolver;
import io.github.rylxes.audit.service.AuditService;
import io.github.rylxes.audit.spi.AuditRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import java.util.ArrayList;
import java.util.List;

/**
 * Spring Boot auto-configuration for the Audit Trail library.
 *
 * <p>
 * Auto-detects the available persistence adapter (JDBC, R2DBC, MongoDB)
 * and web framework (WebFlux, Servlet) on the classpath and registers
 * the appropriate beans.
 * </p>
 */
@AutoConfiguration(after = {
        org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration.class,
        org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration.class
})
@EnableConfigurationProperties(AuditTrailProperties.class)
@ConditionalOnProperty(prefix = "audit.trail", name = "enabled", havingValue = "true", matchIfMissing = true)
@Slf4j
public class AuditTrailAutoConfiguration {

    // -----------------------------------------------------------------------
    // Core beans
    // -----------------------------------------------------------------------

    @Bean
    @ConditionalOnMissingBean
    public CauserResolver causerResolver() {
        return new SpringSecurityCauserResolver();
    }

    @Bean
    @ConditionalOnMissingBean
    public FieldMaskingEnricher fieldMaskingEnricher(AuditTrailProperties props, ObjectMapper objectMapper) {
        return new FieldMaskingEnricher(props.getMasking().getFields(),
                props.getMasking().getMaskValue(), objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public TraceEnricher traceEnricher() {
        Object tracer = null;
        try {
            // Try to get Micrometer Tracer from context
            Class<?> tracerClass = Class.forName("io.micrometer.tracing.Tracer");
            log.debug("Micrometer Tracing found on classpath");
        } catch (ClassNotFoundException e) {
            log.debug("Micrometer Tracing not found — trace enricher will be a no-op");
        }
        return new TraceEnricher(tracer);
    }

    @Bean
    @ConditionalOnMissingBean
    public AuditService auditService(AuditRepository repository,
            ObjectProvider<List<AuditEventEnricher>> enrichersProvider,
            AuditTrailProperties props) {
        List<AuditEventEnricher> enrichers = enrichersProvider.getIfAvailable(ArrayList::new);
        AuditService service = new AuditService(repository, enrichers, props.getAsync().getBufferSize());
        log.info("Audit trail auto-configured with repository: {}", repository.getClass().getSimpleName());
        return service;
    }

    @Bean
    @ConditionalOnMissingBean
    public ActivityLogger activityLogger(AuditService auditService, CauserResolver causerResolver,
            ObjectMapper objectMapper) {
        return new ActivityLogger(auditService, causerResolver, objectMapper);
    }

    // -----------------------------------------------------------------------
    // Persistence adapters (conditional on classpath)
    //
    // Every integration below lives in an optional audit-trail module. Each
    // nested configuration names a class from its module in @ConditionalOnClass
    // (string form), so an app that has, say, the Servlet API but not
    // audit-trail-servlet skips it instead of failing to start. @Bean methods
    // whose return type comes from such a module also give
    // @ConditionalOnMissingBean an explicit type, so Spring never has to load
    // that class to deduce it.
    // -----------------------------------------------------------------------

    @Configuration
    @ConditionalOnClass(name = "io.github.rylxes.audit.jdbc.JdbcAuditRepository")
    @ConditionalOnBean(type = "org.springframework.jdbc.core.JdbcTemplate")
    @ConditionalOnMissingBean(AuditRepository.class)
    static class JdbcAuditRepositoryConfiguration {

        @Bean
        AuditRepository jdbcAuditRepository(org.springframework.jdbc.core.JdbcTemplate jdbcTemplate,
                AuditTrailProperties props) {
            var repo = new io.github.rylxes.audit.jdbc.JdbcAuditRepository(
                    jdbcTemplate, props.getJdbc().getTableName());
            if (props.getJdbc().isAutoCreateSchema()) {
                repo.createSchemaIfNotExists();
                log.info("Audit trail JDBC schema auto-created (table: {})", props.getJdbc().getTableName());
            }
            return repo;
        }
    }

    @Configuration
    @ConditionalOnClass(name = {"org.springframework.r2dbc.core.DatabaseClient",
            "io.github.rylxes.audit.r2dbc.R2dbcAuditRepository"})
    @ConditionalOnMissingBean(AuditRepository.class)
    static class R2dbcAuditRepositoryConfiguration {

        @Bean
        AuditRepository r2dbcAuditRepository(org.springframework.r2dbc.core.DatabaseClient databaseClient,
                AuditTrailProperties props) {
            var repo = new io.github.rylxes.audit.r2dbc.R2dbcAuditRepository(
                    databaseClient, props.getR2dbc().getTableName());
            if (props.getR2dbc().isAutoCreateSchema()) {
                repo.createSchemaIfNotExists().subscribe(
                        v -> log.info("Audit trail R2DBC schema auto-created (table: {})",
                                props.getR2dbc().getTableName()));
            }
            return repo;
        }
    }

    @Configuration
    @ConditionalOnClass(name = {"org.springframework.data.mongodb.core.ReactiveMongoTemplate",
            "io.github.rylxes.audit.mongodb.MongoAuditRepository"})
    @ConditionalOnMissingBean(AuditRepository.class)
    static class MongoAuditRepositoryConfiguration {

        @Bean
        AuditRepository mongoAuditRepository(
                org.springframework.data.mongodb.core.ReactiveMongoTemplate mongoTemplate,
                AuditTrailProperties props) {
            log.info("Audit trail MongoDB adapter configured (collection: {})",
                    props.getMongodb().getCollectionName());
            return new io.github.rylxes.audit.mongodb.MongoAuditRepository(
                    mongoTemplate, props.getMongodb().getCollectionName());
        }
    }

    // InMemory fallback moved to AuditTrailFallbackAutoConfiguration to ensure
    // it runs AFTER all persistence adapter conditions are evaluated.

    // -----------------------------------------------------------------------
    // WebFlux support
    // -----------------------------------------------------------------------

    @Configuration
    @ConditionalOnClass(name = {"org.springframework.web.server.WebFilter",
            "io.github.rylxes.audit.webflux.AuditWebFilter"})
    @ConditionalOnProperty(prefix = "audit.trail.web-filter", name = "enabled", havingValue = "true", matchIfMissing = true)
    static class WebFluxAuditConfiguration {

        @Bean
        @ConditionalOnMissingBean(name = "auditWebFilter")
        io.github.rylxes.audit.webflux.AuditWebFilter auditWebFilter(
                AuditService auditService, CauserResolver causerResolver, AuditTrailProperties props) {
            return new io.github.rylxes.audit.webflux.AuditWebFilter(
                    auditService, causerResolver,
                    props.getWebFilter().getIncludePatterns(),
                    props.getWebFilter().getExcludePatterns());
        }

        @Bean
        @ConditionalOnMissingBean(type = "io.github.rylxes.audit.webflux.ReactiveAuditableAspect")
        @ConditionalOnClass(name = "org.aspectj.lang.annotation.Aspect")
        io.github.rylxes.audit.webflux.ReactiveAuditableAspect reactiveAuditableAspect(
                AuditService auditService, CauserResolver causerResolver) {
            return new io.github.rylxes.audit.webflux.ReactiveAuditableAspect(auditService, causerResolver);
        }
    }

    // -----------------------------------------------------------------------
    // Servlet support
    // -----------------------------------------------------------------------

    @Configuration
    @ConditionalOnClass(name = {"jakarta.servlet.Filter",
            "io.github.rylxes.audit.servlet.AuditServletFilter"})
    @ConditionalOnProperty(prefix = "audit.trail.web-filter", name = "enabled", havingValue = "true", matchIfMissing = true)
    static class ServletAuditConfiguration {

        @Bean
        @ConditionalOnMissingBean(name = "auditServletFilter")
        io.github.rylxes.audit.servlet.AuditServletFilter auditServletFilter(
                AuditService auditService, CauserResolver causerResolver, AuditTrailProperties props) {
            return new io.github.rylxes.audit.servlet.AuditServletFilter(
                    auditService, causerResolver,
                    props.getWebFilter().getIncludePatterns(),
                    props.getWebFilter().getExcludePatterns());
        }

        @Bean
        @ConditionalOnMissingBean(type = "io.github.rylxes.audit.servlet.ServletAuditableAspect")
        @ConditionalOnClass(name = "org.aspectj.lang.annotation.Aspect")
        io.github.rylxes.audit.servlet.ServletAuditableAspect servletAuditableAspect(
                AuditService auditService, CauserResolver causerResolver) {
            return new io.github.rylxes.audit.servlet.ServletAuditableAspect(auditService, causerResolver);
        }
    }

    // -----------------------------------------------------------------------
    // JPA support
    // -----------------------------------------------------------------------

    @Configuration
    @ConditionalOnClass(name = {"jakarta.persistence.EntityManager",
            "io.github.rylxes.audit.jpa.AuditEntityListener"})
    static class JpaAuditConfiguration {

        @Bean
        Object auditEntityListenerConfigurer(AuditService auditService,
                CauserResolver causerResolver,
                ObjectMapper objectMapper) {
            io.github.rylxes.audit.jpa.AuditEntityListener.configure(auditService, causerResolver, objectMapper);
            log.info("Audit trail JPA EntityListener configured");
            return new Object(); // Marker bean
        }
    }

    // -----------------------------------------------------------------------
    // REST endpoints
    // -----------------------------------------------------------------------

    @Configuration
    @ConditionalOnProperty(prefix = "audit.trail.endpoints", name = "enabled", havingValue = "true", matchIfMissing = true)
    static class AuditEndpointConfiguration {

        @Bean
        @ConditionalOnMissingBean
        AuditTrailEndpoint auditTrailEndpoint(AuditRepository repository, AuditTrailProperties props) {
            return new AuditTrailEndpoint(repository, props);
        }
    }

    // -----------------------------------------------------------------------
    // Retention scheduler
    // -----------------------------------------------------------------------

    @Configuration
    @EnableScheduling
    @ConditionalOnProperty(prefix = "audit.trail.retention", name = "enabled", havingValue = "true")
    static class RetentionConfiguration {

        @Bean
        @ConditionalOnMissingBean
        RetentionService retentionService(AuditRepository repository, AuditTrailProperties props) {
            return new RetentionService(repository, props.getRetention().getMaxAge());
        }

        @Bean
        RetentionScheduler retentionScheduler(RetentionService retentionService) {
            return new RetentionScheduler(retentionService);
        }
    }

    static class RetentionScheduler {
        private final RetentionService retentionService;

        RetentionScheduler(RetentionService retentionService) {
            this.retentionService = retentionService;
        }

        @Scheduled(cron = "${audit.trail.retention.cron:0 0 2 * * ?}")
        public void runCleanup() {
            retentionService.cleanup();
        }
    }
}
