package com.example.alert_service.adapter.in.messaging.mapper;

import static com.example.alert_service.adapter.in.messaging.mapper.JsonFields.*;

import com.example.alert_service.domain.exception.InvalidAlertPayloadException;
import com.example.alert_service.domain.model.Alert;
import com.example.alert_service.domain.model.AlertStatus;
import com.example.alert_service.domain.model.Severity;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

/**
 * Native Alertmanager webhook payload (version 4). One delivery is a <em>group</em> of alerts,
 * each with its own {@code status}, so a single delivery may contain both firing and resolved alerts.
 *
 * <p>Identity: {@code fingerprint} is stable for a label set across all its firings, so the
 * occurrence is distinguished by {@code startsAt}. Alertmanager re-sends firing alerts every
 * {@code repeat_interval} with the same {@code startsAt}; those collapse into one occurrence.
 */
public class PrometheusAlertMapper implements SourceAlertMapper {
    /** Alertmanager sends this as {@code endsAt} for alerts that have no end yet. */
    private static final Instant ZERO_TIME = Instant.parse("0001-01-01T00:00:00Z");

    @Override
    public String source() {
        return "prometheus";
    }

    @Override
    public List<Alert> map(JsonNode payload) {
        JsonNode alerts = payload.get("alerts");
        if (alerts == null || !alerts.isArray()) {
            throw new InvalidAlertPayloadException("Prometheus field 'alerts' must be an array");
        }

        Map<String, String> externalLabels = stringMap(payload.get("externalLabels"));
        String groupStatus = text(payload, "status");

        List<Alert> result = new ArrayList<>();
        for (JsonNode alert : alerts) {
            result.add(mapOne(alert, groupStatus, externalLabels));
        }
        return result;
    }

    private Alert mapOne(JsonNode alert, String groupStatus, Map<String, String> externalLabels) {
        Map<String, String> labels = stringMap(alert.get("labels"));
        String statusText = text(alert, "status") != null ? text(alert, "status") : groupStatus;
        AlertStatus status = "resolved".equalsIgnoreCase(statusText) ? AlertStatus.RESOLVED : AlertStatus.FIRING;

        Instant startsAt = requiredInstant(alert, "startsAt");
        Instant endsAt = instant(alert, "endsAt");
        if (status == AlertStatus.FIRING || ZERO_TIME.equals(endsAt)) {
            endsAt = null;
        }

        String environment = firstPresent(labels, "environment", "env");
        if (environment == null) {
            environment = firstPresent(externalLabels, "environment", "env", "cluster");
        }
        String service = firstPresent(labels, "service", "job");

        return new Alert(
                UUID.randomUUID(),
                source(),
                requiredText(alert, "fingerprint"),
                startsAt.toString(),
                status,
                severity(labels.get("severity")),
                labels.get("alertname"),
                environment,
                service,
                firstPresent(labels, "instance", "pod", "service", "job"),
                labels,
                startsAt,
                endsAt);
    }

    private static Severity severity(String value) {
        if (value == null) {
            return Severity.INFO;
        }
        return switch (value.toUpperCase()) {
            case "CRITICAL", "PAGE", "P1" -> Severity.CRITICAL;
            case "WARNING", "WARN", "ERROR", "P2", "P3" -> Severity.WARNING;
            default -> Severity.INFO;
        };
    }
}
