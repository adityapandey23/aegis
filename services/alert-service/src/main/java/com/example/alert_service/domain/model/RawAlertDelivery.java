package com.example.alert_service.domain.model;

import java.time.Instant;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

/**
 * One webhook delivery as accepted by the ingestor, before normalization.
 *
 * @param deliveryId identifies this delivery attempt (not the logical alert); useful for tracing retries
 * @param payload    the source's native body, untouched
 */
public record RawAlertDelivery(UUID deliveryId, String source, Instant receivedAt, JsonNode payload) {}
