package com.example.alert_service.adapter.in.messaging.mapper;

import static org.junit.jupiter.api.Assertions.*;

import com.example.alert_service.domain.model.AlertStatus;
import com.example.alert_service.domain.model.Severity;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class DatadogAlertMapperTest {
    private final JsonMapper json = new JsonMapper();
    private final DatadogAlertMapper mapper = new DatadogAlertMapper();

    @Test
    void triggeredAndRecoveredShareTheCycleKey() {
        var triggered = mapper.map(json.readTree(body("Triggered", "error", "1764496800000")))
                .getFirst();
        var recovered = mapper.map(json.readTree(body("Recovered", "success", "1764497400000")))
                .getFirst();

        assertEquals(AlertStatus.FIRING, triggered.status());
        assertEquals(Severity.CRITICAL, triggered.severity());
        assertEquals("prod", triggered.environment());
        assertEquals("checkout", triggered.service());
        assertEquals("web-1", triggered.resource());
        assertNull(triggered.endsAt());

        assertEquals(AlertStatus.RESOLVED, recovered.status());
        assertNotNull(recovered.endsAt());
        assertEquals(triggered.sourceAlertId(), recovered.sourceAlertId());
        assertEquals(triggered.occurrenceKey(), recovered.occurrenceKey());
    }

    @Test
    void parsesTags() {
        assertEquals(
                Map.of("env", "prod", "service", "a:b", "canary", ""),
                DatadogAlertMapper.parseTags("env:prod, service:a:b,canary,,env:ignored"));
    }

    private static String body(String transition, String alertType, String date) {
        return """
                {"alert_id": "123", "alert_cycle_key": "cycle-9", "transition": "%s", "alert_type": "%s",
                 "title": "High error rate", "hostname": "web-1", "date": "%s",
                 "tags": "env:prod,service:checkout"}
                """.formatted(transition, alertType, date);
    }
}
