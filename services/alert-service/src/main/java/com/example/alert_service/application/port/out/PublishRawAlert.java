package com.example.alert_service.application.port.out;

import com.example.alert_service.domain.model.RawAlertDelivery;

public interface PublishRawAlert {
    /** @throws com.example.alert_service.domain.exception.AlertDeliveryUnconfirmedException if not durably accepted */
    void publish(RawAlertDelivery delivery);
}
