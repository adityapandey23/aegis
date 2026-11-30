package com.example.test_support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.kafka.KafkaContainer;

/** Import into a {@code @SpringBootTest} to get a throwaway single-node Kafka wired into spring.kafka.*. */
@TestConfiguration(proxyBeanMethods = false)
public class KafkaContainerConfiguration {
    /** Keep in step with docker-compose.yml. */
    public static final String IMAGE = "apache/kafka:4.3.1";

    @Bean
    @ServiceConnection
    KafkaContainer kafkaContainer() {
        return new KafkaContainer(IMAGE);
    }
}
