package com.example.alert_service.adapter.in.web;

import com.example.alert_service.application.port.in.ReceiveRawAlert;
import com.example.alert_service.domain.exception.AlertDeliveryUnconfirmedException;
import com.example.alert_service.domain.exception.UnsupportedAlertSourceException;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

/**
 * One endpoint per monitoring source so each tool can post its native payload unchanged,
 * e.g. Alertmanager {@code webhook_configs.url: http://.../api/v1/webhook/prometheus}.
 *
 * <p>202 means the delivery is durably buffered in Kafka. 503 means it is not, and the sender
 * should retry (Alertmanager does this automatically).
 */
@RestController
@RequestMapping("/v1/webhook")
@Profile("ingestor")
public class AlertWebhookController {
    private static final Logger log = LoggerFactory.getLogger(AlertWebhookController.class);

    private final ReceiveRawAlert receiveRawAlert;

    public AlertWebhookController(ReceiveRawAlert receiveRawAlert) {
        this.receiveRawAlert = receiveRawAlert;
    }

    @PostMapping("/{source}")
    public ResponseEntity<Map<String, String>> receive(@PathVariable String source, @RequestBody JsonNode payload) {
        receiveRawAlert.receive(source, payload);
        return ResponseEntity.accepted().body(Map.of("message", "alert accepted"));
    }

    @ExceptionHandler(UnsupportedAlertSourceException.class)
    ResponseEntity<Map<String, String>> unsupportedSource(UnsupportedAlertSourceException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", exception.getMessage()));
    }

    @ExceptionHandler(AlertDeliveryUnconfirmedException.class)
    ResponseEntity<Map<String, String>> deliveryUnconfirmed(AlertDeliveryUnconfirmedException exception) {
        log.warn("Rejecting alert delivery: buffer unavailable", exception);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, "5")
                .body(Map.of("error", "delivery could not be confirmed, retry later"));
    }
}
