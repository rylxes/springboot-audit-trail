package io.github.rylxes.audit.autoconfigure;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.rylxes.audit.spi.AuditRepository;
import io.github.rylxes.audit.test.InMemoryAuditRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.r2dbc.core.DatabaseClient;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Each integration (servlet, WebFlux, JPA, JDBC, R2DBC, MongoDB) lives in its own optional
 * audit-trail module. An application that has the matching Spring/Jakarta classes on its
 * classpath but not the audit-trail module must still start, with that integration skipped.
 */
class AuditTrailAutoConfigurationOptionalModulesTest {

    private static final String SERVLET_MODULE = "io.github.rylxes.audit.servlet";
    private static final String WEBFLUX_MODULE = "io.github.rylxes.audit.webflux";
    private static final String JPA_MODULE = "io.github.rylxes.audit.jpa";
    private static final String JDBC_MODULE = "io.github.rylxes.audit.jdbc";
    private static final String R2DBC_MODULE = "io.github.rylxes.audit.r2dbc";
    private static final String MONGODB_MODULE = "io.github.rylxes.audit.mongodb";

    /** Hidden by default so that only the integration under test is in play. */
    private static final String SPRING_R2DBC = "org.springframework.r2dbc";
    private static final String SPRING_DATA_MONGODB = "org.springframework.data.mongodb";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    AuditTrailAutoConfiguration.class, AuditTrailFallbackAutoConfiguration.class))
            .withBean(ObjectMapper.class, ObjectMapper::new);

    @Test
    void startsWithoutServletModuleWhenServletApiIsPresent() {
        runner.withClassLoader(new FilteredClassLoader(
                        SERVLET_MODULE, WEBFLUX_MODULE, SPRING_R2DBC, SPRING_DATA_MONGODB))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean("auditServletFilter");
                    assertThat(context).doesNotHaveBean("servletAuditableAspect");
                });
    }

    @Test
    void startsWithoutWebFluxModuleWhenSpringWebIsPresent() {
        runner.withClassLoader(new FilteredClassLoader(
                        WEBFLUX_MODULE, SPRING_R2DBC, SPRING_DATA_MONGODB))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean("auditWebFilter");
                    assertThat(context).doesNotHaveBean("reactiveAuditableAspect");
                    assertThat(context).hasBean("servletAuditableAspect");
                });
    }

    @Test
    void skipsJpaListenerWithoutJpaModuleWhenJpaApiIsPresent() {
        runner.withClassLoader(new FilteredClassLoader(JPA_MODULE, SPRING_R2DBC, SPRING_DATA_MONGODB))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean("auditEntityListenerConfigurer");
                });
    }

    @Test
    void fallsBackToInMemoryWithoutJdbcModuleWhenJdbcTemplateBeanIsPresent() {
        runner.withClassLoader(new FilteredClassLoader(JDBC_MODULE, SPRING_R2DBC, SPRING_DATA_MONGODB))
                .withBean(JdbcTemplate.class, () -> new JdbcTemplate(mock(DataSource.class)))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).getBean(AuditRepository.class)
                            .isInstanceOf(InMemoryAuditRepository.class);
                });
    }

    @Test
    void fallsBackToInMemoryWithoutR2dbcModuleWhenSpringR2dbcIsPresent() {
        runner.withClassLoader(new FilteredClassLoader(R2DBC_MODULE, SPRING_DATA_MONGODB))
                .withBean(DatabaseClient.class, () -> mock(DatabaseClient.class))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).getBean(AuditRepository.class)
                            .isInstanceOf(InMemoryAuditRepository.class);
                });
    }

    @Test
    void fallsBackToInMemoryWithoutMongoModuleWhenSpringDataMongoIsPresent() {
        runner.withClassLoader(new FilteredClassLoader(MONGODB_MODULE, SPRING_R2DBC))
                .withBean(ReactiveMongoTemplate.class, () -> mock(ReactiveMongoTemplate.class))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).getBean(AuditRepository.class)
                            .isInstanceOf(InMemoryAuditRepository.class);
                });
    }
}
