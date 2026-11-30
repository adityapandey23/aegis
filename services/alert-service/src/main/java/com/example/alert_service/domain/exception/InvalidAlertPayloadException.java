package com.example.alert_service.domain.exception;

/** The payload can never be normalized; retrying will not help (route to DLQ). */
public class InvalidAlertPayloadException extends RuntimeException {
    public InvalidAlertPayloadException(String message) {
        super(message);
    }

    public InvalidAlertPayloadException(String message, Throwable cause) {
        super(message, cause);
    }
}
