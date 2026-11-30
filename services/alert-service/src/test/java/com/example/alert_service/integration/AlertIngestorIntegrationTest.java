package com.example.alert_service.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.example.test_support.KafkaContainerConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.kafka.KafkaContainer;

/** Ingestor profile boots with Kafka only (no DataSource) and buffers webhook bodies on alerts.raw. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("ingestor")
@Import(KafkaContainerConfiguration.class)
class AlertIngestorIntegrationTest {
    @LocalServerPort
    int port;

    @Autowired
    KafkaContainer kafka;

    @Test
    void webhookBodyLandsOnRawTopicWrappedInDeliveryEnvelope() throws Exception {
        String marker = UUID.randomUUID().toString();

        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(
                        HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/webhook/prometheus"))
                                .header("Content-Type", "application/json")
                                .POST(HttpRequest.BodyPublishers.ofString(
                                        "{\"alerts\": [], \"groupKey\": \"" + marker + "\"}"))
                                .build(),
                        HttpResponse.BodyHandlers.ofString());

        assertEquals(202, response.statusCode(), response.body());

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
            consumer.subscribe(List.of("alerts.raw"));
            Instant deadline = Instant.now().plusSeconds(30);
            while (Instant.now().isBefore(deadline)) {
                for (var record : consumer.poll(Duration.ofMillis(500))) {
                    if (record.value().contains(marker)) {
                        assertEquals(true, record.value().contains("\"source\":\"prometheus\""), record.value());
                        assertEquals(true, record.value().contains("\"deliveryId\""), record.value());
                        return;
                    }
                }
            }
            throw new AssertionError("webhook body never reached alerts.raw");
        }
    }
}
