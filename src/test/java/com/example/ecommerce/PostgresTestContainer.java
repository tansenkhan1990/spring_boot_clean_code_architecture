package com.example.ecommerce;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Starts the same PostgreSQL image the application ships with and wires it into the Spring context
 * through {@link ServiceConnection}, so the datasource URL, username and password are injected
 * automatically and no test ever hard-codes a JDBC URL.
 *
 * <p>The container is a singleton: every test class shares one instance, so the suite pays the
 * startup cost once. Flyway runs the real migrations against it, which means the schema under test
 * is byte-for-byte the schema that runs in production.</p>
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestContainer {

    /** Must match the image in {@code compose.yaml}. */
    private static final DockerImageName POSTGRES_IMAGE = DockerImageName.parse("postgres:17-alpine");

    @Bean
    @ServiceConnection
    @SuppressWarnings("resource")
    PostgreSQLContainer<?> postgresContainer() {
        return new PostgreSQLContainer<>(POSTGRES_IMAGE)
                .withDatabaseName("ecommerce")
                .withUsername("ecommerce")
                .withPassword("ecommerce")
                .withReuse(true);
    }
}
