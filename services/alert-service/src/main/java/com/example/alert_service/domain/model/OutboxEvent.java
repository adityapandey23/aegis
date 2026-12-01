package com.example.alert_service.domain.model;

import java.util.Map;
import java.util.UUID;

/**
 * A pending row in the transactional outbox, ready to be sent to Kafka.
 *
 * @param traceHeaders trace context of the transaction that wrote the row; empty if none
 */
public record OutboxEvent(
        UUID eventId, String eventType, String messageKey, String payload, Map<String, String> traceHeaders) {}
