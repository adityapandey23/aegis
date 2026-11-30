package com.example.alert_service.domain.model;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * One occurrence of an alert, normalized from any monitoring source.
 *
 * <p>Logical identity is {@code (source, sourceAlertId, occurrenceKey)}:
 * retries of the same firing map to the same row, while a later re-fire of the
 * same rule/series gets a new {@code occurrenceKey} and therefore a new alert.
 *
 * @param sourceAlertId stable id of the rule/series at the source (e.g. Alertmanager fingerprint)
 * @param occurrenceKey distinguishes separate firings (e.g. Alertmanager {@code startsAt})
 * @param endsAt        null while firing
 */
public record Alert(
        UUID id,
        String source,
        String sourceAlertId,
        String occurrenceKey,
        AlertStatus status,
        Severity severity,
        String name,
        String environment,
        String service,
        String resource,
        Map<String, String> labels,
        Instant startsAt,
        Instant endsAt) {
    public static final String UNKNOWN = "unknown";

    public Alert {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(sourceAlertId, "sourceAlertId");
        Objects.requireNonNull(occurrenceKey, "occurrenceKey");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(severity, "severity");
        Objects.requireNonNull(startsAt, "startsAt");
        name = Objects.requireNonNullElse(name, UNKNOWN);
        environment = Objects.requireNonNullElse(environment, UNKNOWN);
        service = Objects.requireNonNullElse(service, UNKNOWN);
        resource = Objects.requireNonNullElse(resource, service);
        labels = labels == null ? Map.of() : Map.copyOf(labels);
    }
}
