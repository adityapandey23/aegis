package com.example.alert_service.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.test_support.KafkaContainerConfiguration;
import com.example.test_support.PostgresContainerConfiguration;
import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.tracing.test.autoconfigure.AutoConfigureTracing;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.kafka.KafkaContainer;

/**
 * The trace started upstream (here: a traceparent on the raw record, as the ingestor's instrumented
 * producer would set) must survive the processor and the outbox relay, so the normalized event joins
 * the same trace.
 *
 * <p>Spring Boot 4 only configures real W3C propagation when trace export is enabled, and tests disable
 * export by default, which would silently give a no-op propagator. {@link AutoConfigureTracing} keeps
 * export on; the OTLP exporter itself is switched off so nothing tries to reach a collector.
 *
 * <p>Spans are captured in memory by {@link CapturingSpanExporter} instead of being sent to a collector.
 */
@SpringBootTest(
        properties = {
            "alerts.outbox.poll-interval-ms=100",
            "management.tracing.export.otlp.enabled=false",
            "management.opentelemetry.tracing.export.schedule-delay=100ms"
        })
@AutoConfigureTracing
@ActiveProfiles("processor")
@Import({
    PostgresContainerConfiguration.class,
    KafkaContainerConfiguration.class,
    AlertTracePropagationIntegrationTest.CapturingSpanExporter.class
})
class AlertTracePropagationIntegrationTest {
    @Autowired
    KafkaContainer kafka;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    CapturingSpanExporter spans;

    @Test
    void normalizedEventContinuesTheTraceOfTheRawDelivery() {
        String traceId = UUID.randomUUID().toString().replace("-", "");
        String traceparent = "00-" + traceId + "-00f067aa0ba902b7-01";
        String fingerprint = "fp-" + UUID.randomUUID();

        sendRawWithTraceparent(fingerprint, traceparent);

        ConsumerRecord<String, String> normalized = awaitNormalized(fingerprint);

        Header header = normalized.headers().lastHeader("traceparent");
        assertNotNull(header, "normalized event has no traceparent header");
        String published = new String(header.value(), StandardCharsets.UTF_8);
        assertEquals(traceId, published.split("-")[1], "outbox relay started a new trace: " + published);

        String stored = jdbc.queryForObject(
                "SELECT trace_headers->>'traceparent' FROM alert_outbox WHERE payload->'payload'->>'sourceAlertId' = ?",
                String.class,
                fingerprint);
        assertTrue(stored != null && stored.contains(traceId), "outbox row did not capture the trace: " + stored);
    }

    @Test
    void scheduledPollsCreateNoTracesButRelayWorkJoinsTheAlertTrace() throws InterruptedException {
        String traceId = UUID.randomUUID().toString().replace("-", "");
        String fingerprint = "fp-" + UUID.randomUUID();
        sendRawWithTraceparent(fingerprint, "00-" + traceId + "-00f067aa0ba902b7-01");
        awaitNormalized(fingerprint);

        // The relay polls every 100ms: give it ~30 runs, then let the exporter flush.
        Thread.sleep(3_000);

        List<SpanData> roots = spans.exported().stream()
                .filter(span -> !span.getParentSpanContext().isValid())
                .toList();
        assertTrue(
                roots.isEmpty(),
                "scheduled runs must not start traces, found root spans: "
                        + roots.stream().map(SpanData::getName).distinct().toList());

        assertTrue(
                spans.exported().stream()
                        .anyMatch(span -> span.getTraceId().equals(traceId)
                                && span.getName().equals("outbox relay AlertFired")),
                "relay span missing from the alert's trace");
    }

    /** Collects exported spans in memory; Spring Boot adds every SpanExporter bean to the pipeline. */
    @TestConfiguration(proxyBeanMethods = false)
    static class CapturingSpanExporter implements SpanExporter {
        private final List<SpanData> exported = new CopyOnWriteArrayList<>();

        List<SpanData> exported() {
            return exported;
        }

        @Override
        public CompletableResultCode export(Collection<SpanData> batch) {
            exported.addAll(batch);
            return CompletableResultCode.ofSuccess();
        }

        @Override
        public CompletableResultCode flush() {
            return CompletableResultCode.ofSuccess();
        }

        @Override
        public CompletableResultCode shutdown() {
            return CompletableResultCode.ofSuccess();
        }
    }

    private void sendRawWithTraceparent(String fingerprint, String traceparent) {
        String delivery = """
                {"deliveryId": "%s", "source": "prometheus", "receivedAt": "%s", "payload":
                  {"alerts": [{"status": "firing", "labels": {"alertname": "X", "env": "prod"},
                               "startsAt": "2026-11-30T10:00:00Z", "fingerprint": "%s"}]}}
                """.formatted(UUID.randomUUID(), Instant.now(), fingerprint);

        // Plain producer: Spring's observed KafkaTemplate would replace our traceparent with its own.
        try (var producer = new KafkaProducer<String, String>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class))) {
            var record = new ProducerRecord<String, String>("alerts.raw", delivery);
            record.headers().add("traceparent", traceparent.getBytes(StandardCharsets.UTF_8));
            producer.send(record).get();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private ConsumerRecord<String, String> awaitNormalized(String fingerprint) {
        try (var consumer = new KafkaConsumer<String, String>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG,
                "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class))) {
            consumer.subscribe(List.of("alerts.normalized"));
            Instant deadline = Instant.now().plusSeconds(30);
            while (Instant.now().isBefore(deadline)) {
                for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(500))) {
                    if (record.value().contains(fingerprint)) {
                        return record;
                    }
                }
            }
        }
        throw new AssertionError("no normalized event for " + fingerprint);
    }
}
