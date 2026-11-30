package com.example.alert_service.application.service;

import com.example.alert_service.adapter.in.messaging.mapper.AlertMapperFactory;
import com.example.alert_service.application.port.in.TransformRawAlert;
import com.example.alert_service.domain.exception.InvalidAlertPayloadException;
import com.example.alert_service.domain.model.Alert;
import java.time.DateTimeException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

public class TransformAlertService implements TransformRawAlert {
    private static final Logger log = LoggerFactory.getLogger(TransformAlertService.class);

    private final ObjectMapper objectMapper;
    private final AlertMapperFactory alertMapperFactory;

    public TransformAlertService(ObjectMapper objectMapper, AlertMapperFactory alertMapperFactory) {
        this.objectMapper = objectMapper;
        this.alertMapperFactory = alertMapperFactory;
    }

    /** Parses the ingestor envelope ({@code {deliveryId, source, receivedAt, payload}}) and normalizes the payload. */
    @Override
    public List<Alert> transform(String rawDelivery) {
        try {
            JsonNode envelope = objectMapper.readTree(rawDelivery);
            String source = envelope.required("source").asString();
            JsonNode payload = envelope.required("payload");

            List<Alert> alerts = alertMapperFactory.forSource(source).map(payload);
            log.debug(
                    "Normalized delivery {} from {} into {} alert(s)",
                    envelope.path("deliveryId").asString("?"),
                    source,
                    alerts.size());
            return alerts;
        } catch (JacksonException | DateTimeException | IllegalArgumentException | NullPointerException exception) {
            log.warn("Cannot normalize alert delivery: {}", exception.getMessage());
            throw new InvalidAlertPayloadException(
                    "Cannot normalize alert delivery: " + exception.getMessage(), exception);
        }
    }
}
