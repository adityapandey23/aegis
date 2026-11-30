package com.example.alert_service.configuration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;

/**
 * Topics owned by the Alert Service. Declared here so local/dev environments create them;
 * in AWS (MSK) they should be provisioned by infrastructure code with the same settings.
 */
@Configuration
public class AlertTopicsConfiguration {
    @Bean
    KafkaAdmin.NewTopics alertTopics(
            @Value("${alerts.kafka.raw-topic}") String rawTopic,
            @Value("${alerts.kafka.raw-dlq-topic}") String rawDlqTopic,
            @Value("${alerts.kafka.normalized-topic}") String normalizedTopic,
            @Value("${alerts.kafka.partitions:6}") int partitions,
            @Value("${alerts.kafka.replicas:1}") int replicas) {
        return new KafkaAdmin.NewTopics(
                TopicBuilder.name(rawTopic)
                        .partitions(partitions)
                        .replicas(replicas)
                        .build(),
                TopicBuilder.name(rawDlqTopic).partitions(1).replicas(replicas).build(),
                TopicBuilder.name(normalizedTopic)
                        .partitions(partitions)
                        .replicas(replicas)
                        .build());
    }
}
