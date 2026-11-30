package com.example.alert_service.application.port.in;

import tools.jackson.databind.JsonNode;

public interface ReceiveRawAlert {
    /**
     * Durably accepts a webhook delivery. Returns only once the delivery is safely buffered.
     *
     * @throws com.example.alert_service.domain.exception.UnsupportedAlertSourceException   unknown source
     * @throws com.example.alert_service.domain.exception.AlertDeliveryUnconfirmedException buffer unavailable; caller should retry
     */
    void receive(String source, JsonNode payload);
}
