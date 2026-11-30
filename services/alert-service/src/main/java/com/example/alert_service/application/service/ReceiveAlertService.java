package com.example.alert_service.application.service;

import com.example.alert_service.application.port.in.ReceiveRawAlert;
import com.example.alert_service.application.port.out.PublishRawAlert;
import com.example.alert_service.domain.exception.UnsupportedAlertSourceException;
import com.example.alert_service.domain.model.RawAlertDelivery;
import java.time.Clock;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;

public class ReceiveAlertService implements ReceiveRawAlert {
    private static final Logger log = LoggerFactory.getLogger(ReceiveAlertService.class);

    private final PublishRawAlert publishRawAlert;
    private final Set<String> supportedSources;
    private final Clock clock;

    public ReceiveAlertService(PublishRawAlert publishRawAlert, Set<String> supportedSources, Clock clock) {
        this.publishRawAlert = publishRawAlert;
        this.supportedSources = Set.copyOf(supportedSources);
        this.clock = clock;
    }

    @Override
    public void receive(String source, JsonNode payload) {
        if (!supportedSources.contains(source)) {
            log.warn("Rejected alert delivery from unsupported source '{}'", source);
            throw new UnsupportedAlertSourceException(source);
        }

        RawAlertDelivery delivery = new RawAlertDelivery(UUID.randomUUID(), source, clock.instant(), payload);
        publishRawAlert.publish(delivery);
        log.debug("Accepted alert delivery {} from {}", delivery.deliveryId(), source);
    }
}
