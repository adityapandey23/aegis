package com.example.alert_service.domain.model;

import java.util.UUID;

/** A pending row in the transactional outbox, ready to be sent to Kafka. */
public record OutboxEvent(UUID eventId, String eventType, String messageKey, String payload) {}
