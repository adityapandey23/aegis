package com.example.alert_service.adapter.in.messaging.mapper;

import static com.example.alert_service.adapter.in.messaging.mapper.JsonFields.*;

import com.example.alert_service.domain.model.Alert;
import com.example.alert_service.domain.model.AlertStatus;
import com.example.alert_service.domain.model.Severity;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

/**
 * New Relic workflow webhooks use a user-defined (Handlebars) body. Configure the destination with:
 *
 * <pre>{@code
 * {
 *   "issue_id":   "{{issueId}}",
 *   "state":      "{{state}}",
 *   "priority":   "{{priority}}",
 *   "title":      {{json annotations.title.[0]}},
 *   "entity":     {{json entitiesData.names.[0]}},
 *   "created_at": {{createdAt}},
 *   "updated_at": {{updatedAt}},
 *   "labels":     { "environment": "...", "service": "..." }
 * }
 * }</pre>
 *
 * <p>Identity: one New Relic issue is one occurrence, so {@code issue_id} is both the source id
 * and the occurrence key. {@code CLOSED} maps to RESOLVED; every other state is FIRING.
 */
public class NewRelicAlertMapper implements SourceAlertMapper {
    @Override
    public String source() {
        return "new-relic";
    }

    @Override
    public List<Alert> map(JsonNode payload) {
        String issueId = requiredText(payload, "issue_id");
        AlertStatus status =
                "CLOSED".equalsIgnoreCase(text(payload, "state")) ? AlertStatus.RESOLVED : AlertStatus.FIRING;
        Map<String, String> labels = stringMap(payload.get("labels"));
        Instant createdAt = requiredInstant(payload, "created_at");
        Instant updatedAt = instant(payload, "updated_at");

        return List.of(new Alert(
                UUID.randomUUID(),
                source(),
                issueId,
                issueId,
                status,
                severity(text(payload, "priority")),
                text(payload, "title"),
                firstPresent(labels, "environment", "env"),
                labels.get("service"),
                text(payload, "entity"),
                labels,
                createdAt,
                status == AlertStatus.RESOLVED ? (updatedAt != null ? updatedAt : createdAt) : null));
    }

    private static Severity severity(String priority) {
        if (priority == null) {
            return Severity.INFO;
        }
        return switch (priority.toUpperCase()) {
            case "CRITICAL" -> Severity.CRITICAL;
            case "HIGH", "WARNING" -> Severity.WARNING;
            default -> Severity.INFO;
        };
    }
}
