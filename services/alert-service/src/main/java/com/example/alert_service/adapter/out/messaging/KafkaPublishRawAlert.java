package com.example.alert_service.adapter.out.messaging;

import com.example.alert_service.application.port.out.PublishRawAlert;
import com.example.alert_service.domain.exception.AlertDeliveryUnconfirmedException;
import com.example.alert_service.domain.model.RawAlertDelivery;
import com.example.kafka_starter.KafkaMessagePublishException;
import com.example.kafka_starter.KafkaMessagePublisher;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

public class KafkaPublishRawAlert implements PublishRawAlert {
    private final KafkaMessagePublisher kafkaMessagePublisher;
    private final ObjectMapper objectMapper;
    private final String topic;

    public KafkaPublishRawAlert(KafkaMessagePublisher kafkaMessagePublisher, ObjectMapper objectMapper, String topic) {
        this.kafkaMessagePublisher = kafkaMessagePublisher;
        this.objectMapper = objectMapper;
        this.topic = topic;
    }

    @Override
    public void publish(RawAlertDelivery delivery) {
        ObjectNode envelope = objectMapper.createObjectNode();
        envelope.put("deliveryId", delivery.deliveryId().toString());
        envelope.put("source", delivery.source());
        envelope.put("receivedAt", delivery.receivedAt().toString());
        envelope.set("payload", delivery.payload());

        try {
            // No key: raw deliveries carry no ordering requirement, so spread them across partitions.
            kafkaMessagePublisher.publish(topic, null, objectMapper.writeValueAsString(envelope));
        } catch (KafkaMessagePublishException exception) {
            throw new AlertDeliveryUnconfirmedException(exception);
        }
    }
}
