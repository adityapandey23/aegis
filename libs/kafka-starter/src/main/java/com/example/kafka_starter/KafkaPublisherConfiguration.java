package com.example.kafka_starter;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.core.KafkaTemplate;

@AutoConfiguration(after = KafkaAutoConfiguration.class)
@ConditionalOnClass(KafkaTemplate.class)
public class KafkaPublisherConfiguration {
    @Bean
    @ConditionalOnMissingBean
    @ConfigurationProperties("aegis.kafka.publisher")
    public KafkaPublisherProperties kafkaPublisherProperties() {
        return new KafkaPublisherProperties();
    }

    @Bean
    @ConditionalOnMissingBean
    public KafkaMessagePublisher kafkaMessagePublisher(
            KafkaTemplate<String, String> kafkaTemplate, KafkaPublisherProperties properties) {
        return new KafkaMessagePublisher(kafkaTemplate, properties);
    }
}
