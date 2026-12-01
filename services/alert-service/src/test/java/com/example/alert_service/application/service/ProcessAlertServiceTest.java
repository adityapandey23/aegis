package com.example.alert_service.application.service;

import static org.junit.jupiter.api.Assertions.*;

import com.example.alert_service.application.port.out.AlertRepository;
import com.example.alert_service.application.port.out.OutboxEventRepository;
import com.example.alert_service.domain.model.Alert;
import com.example.alert_service.domain.model.AlertStatus;
import com.example.alert_service.domain.model.OutboxBacklog;
import com.example.alert_service.domain.model.OutboxEvent;
import com.example.alert_service.domain.model.Severity;
import com.example.event_contracts.EventEnvelope;
import com.example.event_contracts.alert.AlertEvent;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;

class ProcessAlertServiceTest {
    private final InMemoryAlerts alerts = new InMemoryAlerts();
    private final RecordingOutbox outbox = new RecordingOutbox();
    private final Deque<List<Alert>> transformed = new ArrayDeque<>();
    private final ProcessAlertService service = new ProcessAlertService(alerts, outbox, raw -> transformed.pop());

    private static final Instant T0 = Instant.parse("2026-11-30T10:00:00Z");

    @Test
    void newFiringOccurrenceEmitsAlertFired() {
        process(alert("fp", T0, AlertStatus.FIRING));

        assertEquals(List.of(AlertEvent.FIRED), outbox.types());
    }

    @Test
    void duplicateFiringDeliveryEmitsNothingMore() {
        process(alert("fp", T0, AlertStatus.FIRING));
        process(alert("fp", T0, AlertStatus.FIRING));
        process(alert("fp", T0, AlertStatus.FIRING));

        assertEquals(List.of(AlertEvent.FIRED), outbox.types());
    }

    @Test
    void resolveOfFiringOccurrenceEmitsAlertResolvedWithOriginalId() {
        Alert firing = alert("fp", T0, AlertStatus.FIRING);
        process(firing);
        process(alert("fp", T0, AlertStatus.RESOLVED));
        process(alert("fp", T0, AlertStatus.RESOLVED));

        assertEquals(List.of(AlertEvent.FIRED, AlertEvent.RESOLVED), outbox.types());
        assertEquals(firing.id(), outbox.payloads().get(1).alertId());
        assertEquals(firing.id().toString(), outbox.keys().get(1), "same key keeps fired/resolved in order");
    }

    @Test
    void reFireAfterResolveIsANewAlert() {
        process(alert("fp", T0, AlertStatus.FIRING));
        process(alert("fp", T0, AlertStatus.RESOLVED));
        process(alert("fp", T0.plusSeconds(3600), AlertStatus.FIRING));

        assertEquals(List.of(AlertEvent.FIRED, AlertEvent.RESOLVED, AlertEvent.FIRED), outbox.types());
        assertNotEquals(
                outbox.payloads().get(0).alertId(), outbox.payloads().get(2).alertId());
    }

    @Test
    void firstSeenAsResolvedEmitsAlertResolved() {
        process(alert("fp", T0, AlertStatus.RESOLVED));

        assertEquals(List.of(AlertEvent.RESOLVED), outbox.types());
    }

    @Test
    void groupedDeliveryIsHandledPerAlert() {
        process(alert("a", T0, AlertStatus.FIRING), alert("b", T0, AlertStatus.FIRING));
        process(alert("a", T0, AlertStatus.FIRING), alert("b", T0, AlertStatus.RESOLVED));

        assertEquals(List.of(AlertEvent.FIRED, AlertEvent.FIRED, AlertEvent.RESOLVED), outbox.types());
    }

    private void process(Alert... batch) {
        transformed.push(List.of(batch));
        service.process("ignored");
    }

    private static Alert alert(String fingerprint, Instant startsAt, AlertStatus status) {
        return new Alert(
                UUID.randomUUID(),
                "prometheus",
                fingerprint,
                startsAt.toString(),
                status,
                Severity.CRITICAL,
                "HighLatency",
                "prod",
                "payment",
                "payment-1",
                Map.of("k", "v"),
                startsAt,
                status == AlertStatus.RESOLVED ? startsAt.plusSeconds(60) : null);
    }

    private static final class InMemoryAlerts implements AlertRepository {
        private final Map<List<String>, Alert> rows = new HashMap<>();

        @Override
        public boolean insertIfAbsent(Alert alert) {
            return rows.putIfAbsent(key(alert), alert) == null;
        }

        @Override
        public Optional<Alert> resolveIfFiring(Alert resolved) {
            Alert stored = rows.get(key(resolved));
            if (stored == null || stored.status() != AlertStatus.FIRING) {
                return Optional.empty();
            }
            Alert updated = new Alert(
                    stored.id(),
                    stored.source(),
                    stored.sourceAlertId(),
                    stored.occurrenceKey(),
                    AlertStatus.RESOLVED,
                    stored.severity(),
                    stored.name(),
                    stored.environment(),
                    stored.service(),
                    stored.resource(),
                    stored.labels(),
                    stored.startsAt(),
                    resolved.endsAt());
            rows.put(key(resolved), updated);
            return Optional.of(updated);
        }

        private static List<String> key(Alert alert) {
            return List.of(alert.source(), alert.sourceAlertId(), alert.occurrenceKey());
        }
    }

    private static final class RecordingOutbox implements OutboxEventRepository {
        private final List<EventEnvelope<?>> events = new ArrayList<>();
        private final List<String> keys = new ArrayList<>();

        @Override
        public void append(EventEnvelope<?> event, String messageKey) {
            events.add(event);
            keys.add(messageKey);
        }

        List<String> types() {
            return events.stream().map(EventEnvelope::eventType).toList();
        }

        List<AlertEvent> payloads() {
            return events.stream().map(e -> (AlertEvent) e.payload()).toList();
        }

        List<String> keys() {
            return keys;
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

        @Override
        public OutboxBacklog backlog() {
            throw new UnsupportedOperationException();
        }
    }
}
