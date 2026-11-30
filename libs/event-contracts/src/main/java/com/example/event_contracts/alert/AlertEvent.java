package com.example.event_contracts.alert;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Payload of events on {@code alerts.normalized}. Vendor-neutral view of one alert occurrence.
 *
 * <p>Event types carried with this payload: {@link #FIRED}, {@link #RESOLVED}.
 *
 * @param alertId       logical identity of this occurrence; stable across retries and the fired/resolved transition
 * @param source        monitoring system, e.g. {@code prometheus}
 * @param sourceAlertId the source's identifier for the alert rule/series (e.g. Alertmanager fingerprint)
 * @param occurrenceKey distinguishes separate firings of the same {@code sourceAlertId}
 * @param status        {@code FIRING} or {@code RESOLVED}
 * @param severity      {@code INFO}, {@code WARNING} or {@code CRITICAL}
 * @param endsAt        null while firing
 */
public record AlertEvent(
        UUID alertId,
        String source,
        String sourceAlertId,
        String occurrenceKey,
        String status,
        String severity,
        String name,
        String environment,
        String service,
        String resource,
        Map<String, String> labels,
        Instant startsAt,
        Instant endsAt) {
    public static final String FIRED = "AlertFired";
    public static final String RESOLVED = "AlertResolved";
    public static final int SCHEMA_VERSION = 1;
}
