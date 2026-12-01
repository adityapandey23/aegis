package com.example.alert_service.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.test_support.KafkaContainerConfiguration;
import com.example.test_support.PostgresContainerConfiguration;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Metrics are recorded in-process (export is off in tests). Same annotations as
 * {@link AlertProcessorIntegrationTest} so the Spring context and containers are reused.
 */
@SpringBootTest(properties = "alerts.outbox.poll-interval-ms=100")
@ActiveProfiles("processor")
@Import({PostgresContainerConfiguration.class, KafkaContainerConfiguration.class})
class AlertMetricsIntegrationTest {
    @Autowired
    MeterRegistry registry;

    @Test
    void outboxBacklogGaugesReadTheRealTable() {
        // The relay publishes continuously, so the backlog settles at zero.
        double pending = registry.get("aegis.outbox.pending").gauge().value();
        double age = registry.get("aegis.outbox.oldest.pending.age").timeGauge().value(TimeUnit.SECONDS);

        assertTrue(pending >= 0, "pending should be a real count, got " + pending);
        assertTrue(age >= 0, "age should be a real duration, got " + age);
    }

    @Test
    void scheduledRelayRunsAreStillTimedEvenThoughTheyAreNotTraced() throws InterruptedException {
        Thread.sleep(1_000); // ~10 relay runs at 100ms

        Timer relay = registry.find("tasks.scheduled.execution")
                .tag("code.function", "publish")
                .timer();

        assertTrue(relay != null, "no tasks.scheduled.execution timer for the outbox relay");
        assertTrue(relay.count() > 0, "relay timer never recorded a run");
        assertEquals(
                0,
                registry.find("tasks.scheduled.execution")
                        .tag("outcome", "ERROR")
                        .timers()
                        .size());
    }
}
