package com.example.kafka_starter;

/**
 * Tuning for {@link KafkaMessagePublisher}. Bound from {@code aegis.kafka.publisher.*}.
 *
 * <p>Named to avoid confusion with Spring Boot's own {@code KafkaProperties}.
 */
public class KafkaPublisherProperties {
    private long publishTimeoutMs = 5000;
    private long retryIntervalMs = 1000;
    private int maxRetries = 3;

    public long getPublishTimeoutMs() {
        return publishTimeoutMs;
    }

    public void setPublishTimeoutMs(long publishTimeoutMs) {
        if (publishTimeoutMs <= 0) {
            throw new IllegalArgumentException("publish-timeout-ms must be positive");
        }
        this.publishTimeoutMs = publishTimeoutMs;
    }

    public long getRetryIntervalMs() {
        return retryIntervalMs;
    }

    public void setRetryIntervalMs(long retryIntervalMs) {
        if (retryIntervalMs < 0) {
            throw new IllegalArgumentException("retry-interval-ms must not be negative");
        }
        this.retryIntervalMs = retryIntervalMs;
    }

    public int getMaxRetries() {
        return maxRetries;
    }

    public void setMaxRetries(int maxRetries) {
        if (maxRetries < 0) {
            throw new IllegalArgumentException("max-retries must not be negative");
        }
        this.maxRetries = maxRetries;
    }
}
