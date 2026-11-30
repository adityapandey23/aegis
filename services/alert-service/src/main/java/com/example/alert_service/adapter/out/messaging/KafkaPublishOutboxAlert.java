package com.example.alert_service.adapter.out.messaging;

import com.example.alert_service.application.port.out.OutboxEventRepository;
import com.example.alert_service.application.port.out.PublishOutboxAlert;
import com.example.alert_service.domain.model.OutboxEvent;
import com.example.kafka_starter.KafkaMessagePublishException;
import com.example.kafka_starter.KafkaMessagePublisher;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

/**
 * Relays pending outbox rows to Kafka. Rows are locked with {@code FOR UPDATE SKIP LOCKED} so
 * several processor instances can run this concurrently without sending the same row twice
 * in the normal case. Delivery is still at-least-once (a crash between send and commit
 * re-sends), so consumers must deduplicate on {@code eventId}.
 */
public class KafkaPublishOutboxAlert implements PublishOutboxAlert {
    private static final Logger log = LoggerFactory.getLogger(KafkaPublishOutboxAlert.class);

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaMessagePublisher kafkaMessagePublisher;
    private final String topic;
    private final int batchSize;
    private final Duration retention;
    private final Clock clock;

    public KafkaPublishOutboxAlert(
            OutboxEventRepository outboxEventRepository,
            KafkaMessagePublisher kafkaMessagePublisher,
            String topic,
            int batchSize,
            Duration retention,
            Clock clock) {
        this.outboxEventRepository = outboxEventRepository;
        this.kafkaMessagePublisher = kafkaMessagePublisher;
        this.topic = topic;
        this.batchSize = batchSize;
        this.retention = retention;
        this.clock = clock;
    }

    @Override
    @Transactional
    @Scheduled(fixedDelayString = "${alerts.outbox.poll-interval-ms}")
    public void publish() {
        List<OutboxEvent> pendingEvents = outboxEventRepository.lockUnpublished(batchSize);
        for (OutboxEvent event : pendingEvents) {
            try {
                kafkaMessagePublisher.publish(topic, event.messageKey(), event.payload());
            } catch (KafkaMessagePublishException exception) {
                // Keep what was already sent marked; the rest stays pending for the next poll.
                // Stopping here also preserves per-key order.
                log.warn("Outbox relay paused: could not publish event {}", event.eventId(), exception);
                return;
            }
            outboxEventRepository.markAsPublished(event.eventId());
        }
    }

    @Transactional
    @Scheduled(fixedDelayString = "${alerts.outbox.cleanup-interval-ms:3600000}")
    public void deletePublished() {
        int deleted =
                outboxEventRepository.deletePublishedBefore(clock.instant().minus(retention));
        if (deleted > 0) {
            log.info("Deleted {} published outbox rows older than {}", deleted, retention);
        }
    }
}
