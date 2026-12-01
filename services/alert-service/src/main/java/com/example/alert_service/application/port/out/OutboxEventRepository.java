package com.example.alert_service.application.port.out;

import com.example.alert_service.domain.model.OutboxBacklog;
import com.example.alert_service.domain.model.OutboxEvent;
import com.example.event_contracts.EventEnvelope;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface OutboxEventRepository {
    /** Must run inside the same transaction as the state change it describes. */
    void append(EventEnvelope<?> event, String messageKey);

    /** Locks the returned rows (SKIP LOCKED) so concurrent publishers don't pick the same ones. */
    List<OutboxEvent> lockUnpublished(int batchSize);

    void markAsPublished(UUID eventId);

    int deletePublishedBefore(Instant cutoff);

    OutboxBacklog backlog();
}
