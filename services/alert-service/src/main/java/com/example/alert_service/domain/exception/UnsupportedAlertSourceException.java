package com.example.alert_service.domain.exception;

public class UnsupportedAlertSourceException extends RuntimeException {
    public UnsupportedAlertSourceException(String source) {
        super("Unsupported alert source: " + source);
    }
}
