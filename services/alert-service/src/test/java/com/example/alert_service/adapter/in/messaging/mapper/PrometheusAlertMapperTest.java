package com.example.alert_service.adapter.in.messaging.mapper;

import static org.junit.jupiter.api.Assertions.*;

import com.example.alert_service.domain.exception.InvalidAlertPayloadException;
import com.example.alert_service.domain.model.Alert;
import com.example.alert_service.domain.model.AlertStatus;
import com.example.alert_service.domain.model.Severity;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class PrometheusAlertMapperTest {
    private final JsonMapper json = new JsonMapper();
    private final PrometheusAlertMapper mapper = new PrometheusAlertMapper();

    @Test
    void mapsEveryAlertInAGroupWithItsOwnStatus() {
        var payload = json.readTree("""
                {
                  "version": "4",
                  "status": "firing",
                  "externalLabels": {"cluster": "prod-eu"},
                  "alerts": [
                    {
                      "status": "firing",
                      "labels": {"alertname": "HighLatency", "service": "payment", "instance": "payment-1:8080",
                                 "severity": "critical", "env": "prod"},
                      "startsAt": "2026-11-30T10:00:00.123456789Z",
                      "endsAt": "0001-01-01T00:00:00Z",
                      "fingerprint": "aaa111"
                    },
                    {
                      "status": "resolved",
                      "labels": {"alertname": "DiskFull", "job": "node", "severity": "warning"},
                      "startsAt": "2026-11-30T09:00:00Z",
                      "endsAt": "2026-11-30T09:30:00Z",
                      "fingerprint": "bbb222"
                    }
                  ]
                }
                """);

        List<Alert> alerts = mapper.map(payload);

        assertEquals(2, alerts.size());

        Alert firing = alerts.get(0);
        assertEquals("aaa111", firing.sourceAlertId());
        assertEquals("2026-11-30T10:00:00.123456789Z", firing.occurrenceKey());
        assertEquals(AlertStatus.FIRING, firing.status());
        assertEquals(Severity.CRITICAL, firing.severity());
        assertEquals("HighLatency", firing.name());
        assertEquals("prod", firing.environment());
        assertEquals("payment", firing.service());
        assertEquals("payment-1:8080", firing.resource());
        assertNull(firing.endsAt(), "zero endsAt of a firing alert must become null");

        Alert resolved = alerts.get(1);
        assertEquals(AlertStatus.RESOLVED, resolved.status());
        assertEquals(Severity.WARNING, resolved.severity());
        assertEquals("prod-eu", resolved.environment(), "falls back to externalLabels.cluster");
        assertEquals("node", resolved.service(), "falls back to job");
        assertEquals(Instant.parse("2026-11-30T09:30:00Z"), resolved.endsAt());
    }

    @Test
    void reFireOfSameFingerprintIsANewOccurrence() {
        var first = mapper.map(json.readTree(single("2026-11-30T10:00:00Z"))).getFirst();
        var refire = mapper.map(json.readTree(single("2026-11-30T12:00:00Z"))).getFirst();

        assertEquals(first.sourceAlertId(), refire.sourceAlertId());
        assertNotEquals(first.occurrenceKey(), refire.occurrenceKey());
    }

    @Test
    void rejectsAlertWithoutFingerprint() {
        var payload = json.readTree("""
                {"alerts": [{"status": "firing", "labels": {}, "startsAt": "2026-11-30T10:00:00Z"}]}
                """);

        assertThrows(InvalidAlertPayloadException.class, () -> mapper.map(payload));
    }

    @Test
    void rejectsPayloadWithoutAlertsArray() {
        assertThrows(InvalidAlertPayloadException.class, () -> mapper.map(json.readTree("{\"alerts\": {}}")));
    }

    private static String single(String startsAt) {
        return """
                {"alerts": [{"status": "firing", "labels": {"alertname": "X"},
                             "startsAt": "%s", "fingerprint": "fp"}]}
                """.formatted(startsAt);
    }
}
