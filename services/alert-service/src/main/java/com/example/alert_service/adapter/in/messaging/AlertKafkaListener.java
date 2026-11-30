package com.example.alert_service.adapter.in.messaging;

import com.example.alert_service.application.port.in.ProcessRawAlert;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Offsets are committed only after {@link ProcessRawAlert#process} returns, i.e. after the DB
 * transaction commits. A crash in between re-delivers the record, which dedup turns into a no-op.
 * Failures are handled by the error handler in {@code AlertProcessorConfiguration}.
 */
@Component
@Profile("processor")
public class AlertKafkaListener {
    private final ProcessRawAlert processRawAlert;

    public AlertKafkaListener(ProcessRawAlert processRawAlert) {
        this.processRawAlert = processRawAlert;
    }

    @KafkaListener(topics = "${alerts.kafka.raw-topic}", groupId = "${alerts.kafka.processor-group}")
    public void onEventReceived(String rawAlert) {
        processRawAlert.process(rawAlert);
    }
}
