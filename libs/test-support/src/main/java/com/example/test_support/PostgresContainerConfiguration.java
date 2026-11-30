package com.example.test_support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Import into a {@code @SpringBootTest} to get a throwaway Postgres wired into the DataSource. */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresContainerConfiguration {
    public static final String IMAGE = "postgres:17";

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer(IMAGE);
    }
}
