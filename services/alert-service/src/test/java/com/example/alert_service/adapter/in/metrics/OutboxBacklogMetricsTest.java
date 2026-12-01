package com.example.alert_service.adapter.in.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.alert_service.application.port.out.OutboxEventRepository;
import com.example.alert_service.domain.model.OutboxBacklog;
import com.example.alert_service.domain.model.OutboxEvent;
import com.example.event_contracts.EventEnvelope;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OutboxBacklogMetricsTest {
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");

    private final FakeOutbox outbox = new FakeOutbox();
    private final MutableClock clock = new MutableClock(NOW);
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();

    @BeforeEach
    void bind() {
        new OutboxBacklogMetrics(outbox, "alert_outbox", Duration.ofSeconds(5), clock).bindTo(registry);
    }

    @Test
    void reportsPendingCountAndAgeOfOldest() {
        outbox.backlog = new OutboxBacklog(42, NOW.minusSeconds(90));

        assertEquals(42, pending());
        assertEquals(90, oldestAgeSeconds());
    }

    @Test
    void ageIsZeroWhenNothingIsPending() {
        outbox.backlog = OutboxBacklog.EMPTY;

        assertEquals(0, pending());
        assertEquals(0, oldestAgeSeconds());
    }

    @Test
    void bothGaugesShareOneQueryUntilTheSnapshotIsStale() {
        outbox.backlog = new OutboxBacklog(1, NOW);

        pending();
        oldestAgeSeconds();
        clock.now = NOW.plusSeconds(4);
        pending();
        assertEquals(1, outbox.queries, "reads within 5s must reuse the snapshot");

        clock.now = NOW.plusSeconds(6);
        pending();
        assertEquals(2, outbox.queries);
    }

    @Test
    void reportsNaNNotZeroWhenTheDatabaseCannotBeRead() {
        outbox.failure = new IllegalStateException("db down");

        assertTrue(Double.isNaN(pending()));
        assertTrue(Double.isNaN(oldestAgeSeconds()));
    }

    private double pending() {
        return registry.get("aegis.outbox.pending")
                .tag("outbox", "alert_outbox")
                .gauge()
                .value();
    }

    private double oldestAgeSeconds() {
        return registry.get("aegis.outbox.oldest.pending.age")
                .tag("outbox", "alert_outbox")
                .timeGauge()
                .value(TimeUnit.SECONDS);
    }

    private static final class FakeOutbox implements OutboxEventRepository {
        OutboxBacklog backlog = OutboxBacklog.EMPTY;
        RuntimeException failure;
        int queries;

        @Override
        public OutboxBacklog backlog() {
            queries++;
            if (failure != null) {
                throw failure;
            }
            return backlog;
        }

        @Override
        public void append(EventEnvelope<?> event, String messageKey) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<OutboxEvent> lockUnpublished(int batchSize) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void markAsPublished(UUID eventId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public int deletePublishedBefore(Instant cutoff) {
            throw new UnsupportedOperationException();
        }
    }

    private static final class MutableClock extends Clock {
        Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }
    }
}
