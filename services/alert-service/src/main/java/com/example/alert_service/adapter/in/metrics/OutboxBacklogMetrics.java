package com.example.alert_service.adapter.in.metrics;

import com.example.alert_service.application.port.out.OutboxEventRepository;
import com.example.alert_service.domain.model.OutboxBacklog;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.TimeGauge;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Exposes how far the outbox relay is behind:
 * <ul>
 *   <li>{@code aegis.outbox.pending}: events written but not yet published. Should hover near 0.</li>
 *   <li>{@code aegis.outbox.oldest.pending.age}: how long the oldest unpublished event has waited. The
 *       better alerting signal: a steadily growing age means publishing is stuck (e.g. Kafka down).</li>
 * </ul>
 *
 * <p>Gauges are read whenever metrics are collected. Both read one cached snapshot, refreshed at most
 * every {@code maxStaleness}, so a collection costs one query. If the query fails, both report NaN
 * (a gap in the graph) rather than a misleading 0.
 */
public class OutboxBacklogMetrics implements MeterBinder {
    private static final Logger log = LoggerFactory.getLogger(OutboxBacklogMetrics.class);

    private final OutboxEventRepository outboxEventRepository;
    private final String outboxName;
    private final Duration maxStaleness;
    private final Clock clock;

    private volatile Snapshot snapshot;

    public OutboxBacklogMetrics(
            OutboxEventRepository outboxEventRepository, String outboxName, Duration maxStaleness, Clock clock) {
        this.outboxEventRepository = outboxEventRepository;
        this.outboxName = outboxName;
        this.maxStaleness = maxStaleness;
        this.clock = clock;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder("aegis.outbox.pending", this, OutboxBacklogMetrics::pending)
                .description("Events written to the outbox but not yet published to Kafka")
                .baseUnit("events")
                .tag("outbox", outboxName)
                .register(registry);

        TimeGauge.builder(
                        "aegis.outbox.oldest.pending.age",
                        this,
                        TimeUnit.SECONDS,
                        OutboxBacklogMetrics::oldestPendingAgeSeconds)
                .description("How long the oldest unpublished outbox event has been waiting (0 if none)")
                .tag("outbox", outboxName)
                .register(registry);
    }

    double pending() {
        OutboxBacklog backlog = current();
        return backlog == null ? Double.NaN : backlog.pending();
    }

    double oldestPendingAgeSeconds() {
        OutboxBacklog backlog = current();
        if (backlog == null) {
            return Double.NaN;
        }
        if (backlog.oldestPendingCreatedAt() == null) {
            return 0;
        }
        return Math.max(
                0,
                Duration.between(backlog.oldestPendingCreatedAt(), clock.instant())
                                .toMillis()
                        / 1000.0);
    }

    /** @return the cached backlog, refreshed if stale; null if it could not be read */
    private synchronized OutboxBacklog current() {
        Instant now = clock.instant();
        if (snapshot == null || snapshot.readAt().plus(maxStaleness).isBefore(now)) {
            OutboxBacklog backlog;
            try {
                backlog = outboxEventRepository.backlog();
            } catch (RuntimeException exception) {
                log.debug("Could not read outbox backlog for metrics", exception);
                backlog = null;
            }
            snapshot = new Snapshot(backlog, now);
        }
        return snapshot.backlog();
    }

    private record Snapshot(OutboxBacklog backlog, Instant readAt) {}
}
