package com.example.alert_service.configuration;

import com.example.alert_service.adapter.in.messaging.mapper.*;
import com.example.alert_service.adapter.in.metrics.OutboxBacklogMetrics;
import com.example.alert_service.adapter.out.messaging.KafkaPublishOutboxAlert;
import com.example.alert_service.adapter.out.persistance.JdbcAlertRepository;
import com.example.alert_service.adapter.out.persistance.JdbcOutboxEventRepository;
import com.example.alert_service.application.port.in.ProcessRawAlert;
import com.example.alert_service.application.port.in.TransformRawAlert;
import com.example.alert_service.application.port.out.AlertRepository;
import com.example.alert_service.application.port.out.OutboxEventRepository;
import com.example.alert_service.application.port.out.PublishOutboxAlert;
import com.example.alert_service.application.service.ProcessAlertService;
import com.example.alert_service.application.service.TransformAlertService;
import com.example.common_observability.TracePropagation;
import com.example.kafka_starter.KafkaMessagePublisher;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.util.backoff.ExponentialBackOff;
import tools.jackson.databind.ObjectMapper;

@Configuration
@Profile("processor")
@EnableScheduling
public class AlertProcessorConfiguration {
    // ----------------Alert Mapper----------------
    @Bean
    SourceAlertMapper datadogAlertMapper() {
        return new DatadogAlertMapper();
    }

    @Bean
    SourceAlertMapper newRelicAlertMapper() {
        return new NewRelicAlertMapper();
    }

    @Bean
    SourceAlertMapper prometheusAlertMapper() {
        return new PrometheusAlertMapper();
    }

    @Bean
    AlertMapperFactory alertMapperFactory(List<SourceAlertMapper> mappers) {
        return new AlertMapperFactory(mappers);
    }

    // ----------------Repositories----------------
    @Bean
    AlertRepository alertRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        return new JdbcAlertRepository(jdbcTemplate, objectMapper);
    }

    @Bean
    OutboxEventRepository alertEventOutbox(
            ObjectMapper objectMapper, JdbcTemplate jdbcTemplate, TracePropagation tracePropagation) {
        return new JdbcOutboxEventRepository(objectMapper, jdbcTemplate, tracePropagation);
    }

    // ----------------Services----------------
    @Bean
    TransformRawAlert transformRawAlert(ObjectMapper objectMapper, AlertMapperFactory alertMapperFactory) {
        return new TransformAlertService(objectMapper, alertMapperFactory);
    }

    @Bean
    ProcessRawAlert processRawAlert(
            AlertRepository alertRepository,
            OutboxEventRepository outboxEventRepository,
            TransformRawAlert transformRawAlert) {
        return new ProcessAlertService(alertRepository, outboxEventRepository, transformRawAlert);
    }

    @Bean
    PublishOutboxAlert publishOutboxAlert(
            OutboxEventRepository outboxEventRepository,
            KafkaMessagePublisher kafkaMessagePublisher,
            @Value("${alerts.kafka.normalized-topic}") String topic,
            @Value("${alerts.outbox.batch-size:100}") int batchSize,
            @Value("${alerts.outbox.retention:P7D}") Duration retention,
            TracePropagation tracePropagation) {
        return new KafkaPublishOutboxAlert(
                outboxEventRepository,
                kafkaMessagePublisher,
                topic,
                batchSize,
                retention,
                Clock.systemUTC(),
                tracePropagation);
    }

    // ----------------Metrics----------------
    @Bean
    OutboxBacklogMetrics outboxBacklogMetrics(OutboxEventRepository outboxEventRepository) {
        return new OutboxBacklogMetrics(
                outboxEventRepository, "alert_outbox", Duration.ofSeconds(5), Clock.systemUTC());
    }

    // ----------------Kafka error handling----------------

    /**
     * Two classes of failure on {@code alerts.raw}:
     * <ul>
     *   <li>Infrastructure (DB down, connection lost): retry with backoff, without limit. The partition
     *       stalls, which is the backpressure we want; Kafka keeps buffering and nothing is lost.</li>
     *   <li>Everything else (bad payload, unknown source, bugs): retrying cannot help, so the record goes
     *       straight to the DLQ topic, where it can be inspected and replayed.</li>
     * </ul>
     * Spring Boot wires this bean into the default listener container factory.
     */
    @Bean
    DefaultErrorHandler kafkaErrorHandler(
            KafkaTemplate<String, String> kafkaTemplate, @Value("${alerts.kafka.raw-dlq-topic}") String dlqTopic) {
        // Partition -1 lets the producer choose, so the DLQ needs no particular partition count.
        var recoverer = new DeadLetterPublishingRecoverer(
                kafkaTemplate, (record, exception) -> new TopicPartition(dlqTopic, -1));

        var backOff = new ExponentialBackOff(1_000, 2.0);
        backOff.setMaxInterval(30_000);

        var handler = new DefaultErrorHandler(recoverer, backOff);
        handler.defaultFalse();
        handler.addRetryableExceptions(
                TransientDataAccessException.class,
                RecoverableDataAccessException.class,
                DataAccessResourceFailureException.class,
                CannotCreateTransactionException.class);
        return handler;
    }
}
