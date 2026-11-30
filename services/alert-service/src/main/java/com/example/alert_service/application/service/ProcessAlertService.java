package com.example.alert_service.application.service;

import com.example.alert_service.application.port.in.ProcessRawAlert;
import com.example.alert_service.application.port.in.TransformRawAlert;
import com.example.alert_service.application.port.out.AlertRepository;
import com.example.alert_service.application.port.out.OutboxEventRepository;
import com.example.alert_service.domain.model.Alert;
import com.example.alert_service.domain.model.AlertStatus;
import com.example.event_contracts.EventEnvelope;
import com.example.event_contracts.alert.AlertEvent;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deduplicates normalized alerts and records one outbox event per accepted state transition:
 * <ul>
 *   <li>new occurrence -> {@code AlertFired} (or {@code AlertResolved} if first seen already resolved)</li>
 *   <li>known FIRING occurrence now RESOLVED -> {@code AlertResolved}</li>
 *   <li>anything else (retries, repeat notifications) -> no-op</li>
 * </ul>
 */
public class ProcessAlertService implements ProcessRawAlert {
    private static final Logger log = LoggerFactory.getLogger(ProcessAlertService.class);

    private final AlertRepository alertRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final TransformRawAlert transformRawAlert;

    public ProcessAlertService(
            AlertRepository alertRepository,
            OutboxEventRepository outboxEventRepository,
            TransformRawAlert transformRawAlert) {
        this.alertRepository = alertRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.transformRawAlert = transformRawAlert;
    }

    @Transactional
    @Override
    public void process(String rawAlert) {
        List<Alert> alerts = transformRawAlert.transform(rawAlert);

        for (Alert alert : alerts) {
            if (alertRepository.insertIfAbsent(alert)) {
                String eventType = alert.status() == AlertStatus.FIRING ? AlertEvent.FIRED : AlertEvent.RESOLVED;
                append(eventType, alert);
                continue;
            }

            if (alert.status() == AlertStatus.RESOLVED) {
                alertRepository
                        .resolveIfFiring(alert)
                        .ifPresentOrElse(
                                stored -> append(AlertEvent.RESOLVED, stored),
                                () -> log.debug("Duplicate resolve for {}/{}", alert.source(), alert.sourceAlertId()));
                continue;
            }

            log.debug("Duplicate firing delivery for {}/{}", alert.source(), alert.sourceAlertId());
        }
    }

    private void append(String eventType, Alert alert) {
        log.info(
                "{} {} ({}/{} {} in {})",
                eventType,
                alert.id(),
                alert.source(),
                alert.sourceAlertId(),
                alert.name(),
                alert.environment());
        outboxEventRepository.append(
                EventEnvelope.of(eventType, AlertEvent.SCHEMA_VERSION, toEvent(alert)),
                alert.id().toString());
    }

    static AlertEvent toEvent(Alert alert) {
        return new AlertEvent(
                alert.id(),
                alert.source(),
                alert.sourceAlertId(),
                alert.occurrenceKey(),
                alert.status().name(),
                alert.severity().name(),
                alert.name(),
                alert.environment(),
                alert.service(),
                alert.resource(),
                alert.labels(),
                alert.startsAt(),
                alert.endsAt());
    }
}
