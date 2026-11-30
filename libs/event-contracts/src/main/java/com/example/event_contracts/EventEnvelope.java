package com.example.event_contracts;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Wrapper for every integration event published on the internal Kafka backbone.
 *
 * @param eventId       unique per event; consumers use it for idempotency (inbox / processed-event table)
 * @param eventType     discriminator, e.g. {@code AlertFired}; lets one topic carry several event types
 * @param schemaVersion version of the payload shape for {@code eventType}; bump on breaking changes
 * @param occurredAt    when the producing service recorded the fact
 * @param payload       the event body
 */
public record EventEnvelope<T>(UUID eventId, String eventType, int schemaVersion, Instant occurredAt, T payload) {
    public EventEnvelope {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(occurredAt, "occurredAt");
        Objects.requireNonNull(payload, "payload");
    }

    public static <T> EventEnvelope<T> of(String eventType, int schemaVersion, T payload) {
        return new EventEnvelope<>(UUID.randomUUID(), eventType, schemaVersion, Instant.now(), payload);
    }
}
