package com.example.alert_service.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.example.test_support.KafkaContainerConfiguration;
import com.example.test_support.PostgresContainerConfiguration;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.kafka.KafkaContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs the processor profile against real Postgres + Kafka: alerts.raw -> DB + outbox -> alerts.normalized.
 * Every test uses its own fingerprint so tests don't see each other's events.
 */
@SpringBootTest(properties = "alerts.outbox.poll-interval-ms=100")
@ActiveProfiles("processor")
@Import({PostgresContainerConfiguration.class, KafkaContainerConfiguration.class})
class AlertProcessorIntegrationTest {
    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    @Autowired
    KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    KafkaContainer kafka;

    @Autowired
    JdbcTemplate jdbc;

    private final JsonMapper json = new JsonMapper();
    private KafkaConsumer<String, String> consumer;

    @BeforeEach
    void subscribe() {
        consumer = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG,
                "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class));
    }

    @AfterEach
    void close() {
        consumer.close();
    }

    @Test
    void firingRetriesAndResolveProduceExactlyTwoEvents() throws Exception {
        String fingerprint = "fp-" + UUID.randomUUID();
        String startsAt = "2026-11-30T10:00:00Z";

        send(prometheus(fingerprint, "firing", startsAt));
        send(prometheus(fingerprint, "firing", startsAt)); // Alertmanager retry / repeat_interval
        send(prometheus(fingerprint, "resolved", startsAt));
        send(prometheus(fingerprint, "resolved", startsAt));

        List<JsonNode> events = awaitEvents(
                "alerts.normalized",
                e -> fingerprint.equals(e.at("/payload/sourceAlertId").asString()),
                2);
        Thread.sleep(1_000);
        events = drain(
                events, e -> fingerprint.equals(e.at("/payload/sourceAlertId").asString()));

        assertEquals(2, events.size(), "retries must not produce extra events: " + events);
        assertEquals("AlertFired", events.get(0).get("eventType").asString());
        assertEquals("AlertResolved", events.get(1).get("eventType").asString());
        assertEquals(events.get(0).at("/payload/alertId"), events.get(1).at("/payload/alertId"));
        assertEquals("prod", events.get(0).at("/payload/environment").asString());

        assertEquals(
                "RESOLVED",
                jdbc.queryForObject("SELECT status FROM alerts WHERE source_alert_id = ?", String.class, fingerprint));
    }

    @Test
    void unparseableDeliveryGoesToDlqAndDoesNotBlockTheNextOne() {
        String fingerprint = "fp-" + UUID.randomUUID();
        String marker = "garbage-" + UUID.randomUUID();

        kafkaTemplate.send("alerts.raw", "{\"source\": \"prometheus\", \"payload\": {\"alerts\": \"" + marker + "\"}}");
        send(prometheus(fingerprint, "firing", "2026-11-30T11:00:00Z"));

        awaitEvents("alerts.raw.dlq", e -> e.toString().contains(marker), 1);
        awaitEvents(
                "alerts.normalized",
                e -> fingerprint.equals(e.at("/payload/sourceAlertId").asString()),
                1);
    }

    private void send(String prometheusBody) {
        String delivery = """
                {"deliveryId": "%s", "source": "prometheus", "receivedAt": "%s", "payload": %s}
                """.formatted(UUID.randomUUID(), Instant.now(), prometheusBody);
        kafkaTemplate.send("alerts.raw", delivery).join();
    }

    private static String prometheus(String fingerprint, String status, String startsAt) {
        return """
                {"version": "4", "status": "%2$s", "alerts": [{
                  "status": "%2$s",
                  "labels": {"alertname": "HighLatency", "service": "payment", "env": "prod", "severity": "critical"},
                  "startsAt": "%3$s",
                  "endsAt": "%4$s",
                  "fingerprint": "%1$s"
                }]}
                """.formatted(
                        fingerprint,
                        status,
                        startsAt,
                        status.equals("resolved") ? "2026-11-30T10:05:00Z" : "0001-01-01T00:00:00Z");
    }

    private List<JsonNode> awaitEvents(String topic, Predicate<JsonNode> filter, int expected) {
        consumer.unsubscribe();
        consumer.subscribe(List.of(topic));
        List<JsonNode> matched = new ArrayList<>();
        Instant deadline = Instant.now().plus(TIMEOUT);
        while (matched.size() < expected) {
            if (Instant.now().isAfter(deadline)) {
                throw new AssertionError(
                        "Timed out waiting for " + expected + " events on " + topic + ", got " + matched);
            }
            poll(filter, matched);
        }
        return matched;
    }

    private List<JsonNode> drain(List<JsonNode> matched, Predicate<JsonNode> filter) {
        List<JsonNode> all = new ArrayList<>(matched);
        poll(filter, all);
        return all;
    }

    private void poll(Predicate<JsonNode> filter, List<JsonNode> into) {
        for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(500))) {
            JsonNode node = json.readTree(record.value());
            if (filter.test(node)) {
                into.add(node);
            }
        }
    }
}
