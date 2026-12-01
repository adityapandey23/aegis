package com.example.alert_service.domain.model;

import java.time.Instant;

/**
 * Snapshot of events written to the outbox but not yet published to Kafka.
 *
 * @param pending                number of unpublished events
 * @param oldestPendingCreatedAt when the oldest unpublished event was written; null if none are pending
 */
public record OutboxBacklog(long pending, Instant oldestPendingCreatedAt) {
    public static final OutboxBacklog EMPTY = new OutboxBacklog(0, null);
}
