package com.example.alert_service.adapter.in.messaging.mapper;

import static com.example.alert_service.adapter.in.messaging.mapper.JsonFields.*;

import com.example.alert_service.domain.model.Alert;
import com.example.alert_service.domain.model.AlertStatus;
import com.example.alert_service.domain.model.Severity;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

/**
 * Datadog webhooks use a user-defined body. Configure the Datadog webhook integration with:
 *
 * <pre>{@code
 * {
 *   "alert_id":        "$ALERT_ID",
 *   "alert_cycle_key": "$ALERT_CYCLE_KEY",
 *   "transition":      "$ALERT_TRANSITION",
 *   "alert_type":      "$ALERT_TYPE",
 *   "title":           "$EVENT_TITLE",
 *   "hostname":        "$HOSTNAME",
 *   "date":            "$DATE",
 *   "tags":            "$TAGS"
 * }
 * }</pre>
 *
 * <p>Identity: {@code alert_id} is the monitor; {@code alert_cycle_key} is the same for every
 * notification in one trigger→recover cycle, so it identifies the occurrence.
 * {@code tags} ({@code "env:prod,service:payment"}) become labels; {@code env} and {@code service}
 * tags populate environment and service.
 */
public class DatadogAlertMapper implements SourceAlertMapper {
    @Override
    public String source() {
        return "datadog";
    }

    @Override
    public List<Alert> map(JsonNode payload) {
        Map<String, String> labels = parseTags(text(payload, "tags"));
        String transition = text(payload, "transition");
        AlertStatus status = transition != null && transition.toLowerCase().startsWith("recover")
                ? AlertStatus.RESOLVED
                : AlertStatus.FIRING;
        Instant date = requiredInstant(payload, "date");

        return List.of(new Alert(
                UUID.randomUUID(),
                source(),
                requiredText(payload, "alert_id"),
                requiredText(payload, "alert_cycle_key"),
                status,
                severity(text(payload, "alert_type")),
                text(payload, "title"),
                firstPresent(labels, "env", "environment"),
                labels.get("service"),
                text(payload, "hostname") != null ? text(payload, "hostname") : labels.get("host"),
                labels,
                date,
                status == AlertStatus.RESOLVED ? date : null));
    }

    /** Datadog renders $TAGS as a comma-separated list of {@code key:value} (or bare) tags. */
    static Map<String, String> parseTags(String tags) {
        Map<String, String> result = new LinkedHashMap<>();
        if (tags == null) {
            return result;
        }
        for (String tag : tags.split(",")) {
            String trimmed = tag.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            int colon = trimmed.indexOf(':');
            if (colon > 0) {
                result.putIfAbsent(trimmed.substring(0, colon), trimmed.substring(colon + 1));
            } else {
                result.putIfAbsent(trimmed, "");
            }
        }
        return result;
    }

    private static Severity severity(String alertType) {
        if (alertType == null) {
            return Severity.INFO;
        }
        return switch (alertType.toLowerCase()) {
            case "error" -> Severity.CRITICAL;
            case "warning" -> Severity.WARNING;
            default -> Severity.INFO;
        };
    }
}
