package com.example.alert_service.configuration;

import com.example.alert_service.adapter.out.messaging.KafkaPublishRawAlert;
import com.example.alert_service.application.port.in.ReceiveRawAlert;
import com.example.alert_service.application.port.out.PublishRawAlert;
import com.example.alert_service.application.service.ReceiveAlertService;
import com.example.kafka_starter.KafkaMessagePublisher;
import java.time.Clock;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import tools.jackson.databind.ObjectMapper;

@Configuration
@Profile("ingestor")
public class AlertIngestorConfiguration {
    @Bean
    PublishRawAlert publishRawAlert(
            KafkaMessagePublisher kafkaMessagePublisher,
            ObjectMapper objectMapper,
            @Value("${alerts.kafka.raw-topic}") String topic) {
        return new KafkaPublishRawAlert(kafkaMessagePublisher, objectMapper, topic);
    }

    @Bean
    ReceiveRawAlert receiveRawAlert(
            PublishRawAlert publisher, @Value("${alerts.ingest.supported-sources}") Set<String> supportedSources) {
        return new ReceiveAlertService(publisher, supportedSources, Clock.systemUTC());
    }
}
